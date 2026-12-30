package com.unplugguard.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.unplugguard.app.UnplugGuardApp
import com.unplugguard.app.data.GuardEffect
import com.unplugguard.app.data.GuardEventOutcome
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardRestorePlanner
import com.unplugguard.app.data.GuardSettings
import com.unplugguard.app.data.GuardStateRepository
import com.unplugguard.app.data.GuardStatus
import com.unplugguard.app.data.LastGuardEvent
import com.unplugguard.app.data.RestoreAction
import com.unplugguard.app.ui.AlarmActivity
import com.unplugguard.app.ui.MainActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class GuardForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val initialLoadComplete = CompletableDeferred<Unit>()
    private val commandMutex = Mutex()
    private lateinit var preferences: GuardPreferences
    private lateinit var alarmController: AlarmController
    private lateinit var notificationManager: NotificationManager
    private var graceWakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var currentSettings = GuardSettings()
    @Volatile
    private var settingsLoaded = false
    private var receiversRegistered = false
    private var graceJob: Job? = null
    private var elapsedJob: Job? = null
    private var testAutoStopJob: Job? = null
    private var lastUnplugTimestampMs: Long? = null

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!settingsLoaded && intent.action != Intent.ACTION_BATTERY_CHANGED) {
                serviceScope.launch {
                    initialLoadComplete.await()
                    commandMutex.withLock {
                        handleSystemBroadcast(intent)
                    }
                }
                return
            }
            handleSystemBroadcast(intent)
        }
    }

    private fun handleSystemBroadcast(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BATTERY_CHANGED -> syncBatteryFromIntent(intent)

            Intent.ACTION_POWER_DISCONNECTED -> {
                val outcome = GuardStateRepository.onPowerDisconnected(currentSettings.graceSec)
                if (outcome.previous == GuardStatus.ARMED &&
                    (outcome.next == GuardStatus.GRACE || outcome.next == GuardStatus.ALARMING)
                ) {
                    val now = System.currentTimeMillis()
                    lastUnplugTimestampMs = now
                    persistGuardState(outcome.next, now)
                }
                handleEffects(outcome.effects)
                updateNotificationForState()
                requestTileRefresh()
            }

            Intent.ACTION_POWER_CONNECTED -> {
                val outcome = GuardStateRepository.onPowerConnected(
                    disarmOnReplug = currentSettings.disarmOnReplug,
                    rearmOnPlugIn = currentSettings.rearmOnPlugIn
                )
                if (outcome.previous == GuardStatus.GRACE && outcome.next == GuardStatus.ARMED) {
                    recordLastEventIfPending(GuardEventOutcome.REPLUG_DISARMED)
                }
                if (outcome.previous != outcome.next) {
                    persistGuardState(outcome.next)
                }
                handleEffects(outcome.effects)
                updateNotificationForState()
                requestTileRefresh()
            }

            Intent.ACTION_SCREEN_OFF -> {
                val outcome = GuardStateRepository.onScreenOff(currentSettings.autoArmOnScreenOff)
                if (outcome.previous != outcome.next) {
                    persistGuardState(outcome.next)
                    updateNotificationForState()
                    requestTileRefresh()
                }
            }

            VOLUME_CHANGED_ACTION -> {
                val stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                if (stream == AudioManager.STREAM_ALARM &&
                    GuardStateRepository.state.value.guardStatus == GuardStatus.ALARMING
                ) {
                    alarmController.enforceMaxAlarmVolume()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = GuardPreferences(applicationContext)
        alarmController = AlarmController(applicationContext).apply {
            onAlarmVolumeSaved = { volume ->
                UnplugGuardApp.appScope.launch {
                    withContext(NonCancellable) {
                        preferences.saveSavedAlarmVolume(volume)
                    }
                }
            }
        }
        notificationManager = getSystemService(NotificationManager::class.java)

        serviceScope.launch {
            try {
                currentSettings = preferences.settingsFlow.first()
            } catch (_: Exception) {
            } finally {
                settingsLoaded = true
                initialLoadComplete.complete(Unit)
            }
            preferences.settingsFlow.collect { settings ->
                currentSettings = settings
            }
        }

        registerDynamicReceivers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Critical: promote immediately inside onStartCommand() to prevent ForegroundServiceDidNotStartInTimeException.
        val isAlarmStart = intent?.action == ACTION_TEST_ALARM ||
            GuardStateRepository.state.value.guardStatus == GuardStatus.ALARMING
        promoteToForeground(includeMediaPlayback = isAlarmStart)

        val action = intent?.action
        serviceScope.launch {
            initialLoadComplete.await()
            commandMutex.withLock {
                handleStartAction(action)
            }
        }

        return START_STICKY
    }

    private suspend fun handleStartAction(action: String?) {
        when (action) {
            ACTION_ARM -> {
                syncStickyBattery()
                val outcome = GuardStateRepository.arm()
                if (outcome.next == GuardStatus.ARMED) {
                    persistGuardState(GuardStatus.ARMED)
                    updateNotificationForState()
                    requestTileRefresh()
                } else if (outcome.next == GuardStatus.IDLE) {
                    // Couldn't arm because charger isn't connected; stop cleanly unless a standby mode is on.
                    if (!currentSettings.autoArmOnScreenOff && !currentSettings.rearmOnPlugIn) {
                        stopGuardService()
                    } else {
                        updateNotificationForState()
                    }
                }
            }

            ACTION_STANDBY -> {
                syncStickyBattery()
                updateNotificationForState()
                requestTileRefresh()
            }

            ACTION_STOP_STANDBY -> {
                if (GuardStateRepository.state.value.guardStatus == GuardStatus.IDLE) {
                    requestTileRefresh()
                    stopGuardService()
                }
            }

            ACTION_TEST_ALARM -> {
                startTestAlarmSequence()
            }

            ACTION_DISARM -> {
                disarmAndStop()
            }

            ACTION_RESTORE, null -> {
                restorePersistedStateIfNeeded()
            }

            else -> {
                syncStickyBattery()
                updateNotificationForState()
            }
        }
    }

    private suspend fun restorePersistedStateIfNeeded() {
        syncStickyBattery()
        // If this process is already holding a live non-IDLE state, don't overwrite it with a potentially lagging read.
        if (GuardStateRepository.state.value.guardStatus != GuardStatus.IDLE) {
            updateNotificationForState()
            requestTileRefresh()
            return
        }

        val persisted = try {
            preferences.persistedStateFlow.first()
        } catch (_: Exception) {
            updateNotificationForState()
            return
        }

        if (persisted.status == GuardStatus.IDLE && persisted.savedAlarmVolume != null) {
            alarmController.restoreAlarmVolumeIfNeeded(persisted.savedAlarmVolume)
            UnplugGuardApp.appScope.launch {
                withContext(NonCancellable) {
                    preferences.saveSavedAlarmVolume(null)
                }
            }
        }

        val plan = GuardRestorePlanner.plan(
            persistedStatus = persisted.status,
            unplugTimestampMs = persisted.unplugTimestampMs,
            nowMs = System.currentTimeMillis(),
            graceSec = currentSettings.graceSec,
            isPluggedIn = GuardStateRepository.state.value.isCharging,
            autoArmOnScreenOff = currentSettings.autoArmOnScreenOff,
            rearmOnPlugIn = currentSettings.rearmOnPlugIn
        )

        when (plan) {
            RestoreAction.ResumeAlarm -> {
                lastUnplugTimestampMs = persisted.unplugTimestampMs ?: System.currentTimeMillis()
                GuardStateRepository.restoreStatus(GuardStatus.ALARMING)
                triggerAlarm(isTest = false, initialSavedVolume = persisted.savedAlarmVolume)
            }

            is RestoreAction.ResumeGrace -> {
                lastUnplugTimestampMs = persisted.unplugTimestampMs
                GuardStateRepository.restoreStatus(GuardStatus.GRACE, plan.remainingSec)
                startGraceCountdown(plan.remainingSec)
            }

            RestoreAction.TriggerAlarmNow -> {
                val unplugTs = persisted.unplugTimestampMs ?: System.currentTimeMillis()
                lastUnplugTimestampMs = unplugTs
                GuardStateRepository.restoreStatus(GuardStatus.ALARMING)
                persistGuardState(GuardStatus.ALARMING, unplugTs)
                triggerAlarm(isTest = false, initialSavedVolume = persisted.savedAlarmVolume)
            }

            is RestoreAction.StartGraceNow -> {
                val unplugTs = System.currentTimeMillis()
                lastUnplugTimestampMs = unplugTs
                GuardStateRepository.restoreStatus(GuardStatus.GRACE, plan.graceSec)
                persistGuardState(GuardStatus.GRACE, unplugTs)
                startGraceCountdown(plan.graceSec)
            }

            RestoreAction.StayArmed -> {
                GuardStateRepository.restoreStatus(GuardStatus.ARMED)
                updateNotificationForState()
                requestTileRefresh()
            }

            RestoreAction.StayStandby -> {
                updateNotificationForState()
                requestTileRefresh()
            }

            RestoreAction.StopService -> {
                stopGuardService()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cancelTimers()
        alarmController.stop()
        unregisterDynamicReceivers()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(includeMediaPlayback: Boolean) {
        val notification = buildMonitoringNotification()
        val fgsType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                if (includeMediaPlayback) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
            }

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                if (includeMediaPlayback) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            }

            else -> 0
        }

        ServiceCompat.startForeground(
            this,
            UnplugGuardApp.NOTIFICATION_ID_MONITORING,
            notification,
            fgsType
        )
    }

    private fun registerDynamicReceivers() {
        if (receiversRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(VOLUME_CHANGED_ACTION)
        }
        val stickyBattery = ContextCompat.registerReceiver(
            this,
            systemReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        stickyBattery?.let { syncBatteryFromIntent(it) }
        receiversRegistered = true
    }

    private fun unregisterDynamicReceivers() {
        if (!receiversRegistered) return
        receiversRegistered = false
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Exception) {
        }
    }

    private fun syncStickyBattery() {
        val sticky = ContextCompat.registerReceiver(
            this,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        sticky?.let { syncBatteryFromIntent(it) }
    }

    private fun syncBatteryFromIntent(intent: Intent) {
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0

        GuardStateRepository.updateBattery(isCharging, pct)
    }

    private fun handleEffects(effects: List<GuardEffect>) {
        for (effect in effects) {
            when (effect) {
                GuardEffect.None -> Unit
                is GuardEffect.StartGraceTimer -> startGraceCountdown(effect.graceSec)
                GuardEffect.CancelGraceTimer -> {
                    graceJob?.cancel()
                    graceJob = null
                    releaseGraceWakeLock()
                }
                GuardEffect.StartAlarm -> triggerAlarm(isTest = false)
                GuardEffect.StopAlarm -> {
                    cancelTimers()
                    alarmController.stop()
                    notificationManager.cancel(UnplugGuardApp.NOTIFICATION_ID_ALARM)
                }
            }
        }
    }

    private fun startGraceCountdown(graceSec: Int) {
        graceJob?.cancel()
        acquireGraceWakeLock(graceSec)
        alarmController.playGracePulse()
        graceJob = serviceScope.launch {
            var remaining = graceSec
            GuardStateRepository.updateGraceRemaining(remaining)
            while (remaining > 0 && isActive) {
                updateNotificationForState()
                delay(1000L)
                remaining -= 1
                GuardStateRepository.updateGraceRemaining(remaining)
            }
            val outcome = GuardStateRepository.onGraceExpired()
            if (outcome.previous == GuardStatus.GRACE && outcome.next == GuardStatus.ALARMING) {
                persistGuardState(GuardStatus.ALARMING, lastUnplugTimestampMs)
            }
            handleEffects(outcome.effects)
            updateNotificationForState()
            requestTileRefresh()
        }
    }

    private fun startTestAlarmSequence() {
        val current = GuardStateRepository.state.value
        if (current.guardStatus != GuardStatus.IDLE && !current.isTestAlarm) {
            updateNotificationForState()
            return
        }
        cancelTimers()
        if (!current.isTestAlarm) {
            val outcome = GuardStateRepository.startTestAlarm()
            if (outcome.next != GuardStatus.ALARMING) {
                return
            }
        }
        triggerAlarm(isTest = true)
        testAutoStopJob = serviceScope.launch {
            delay(3000L)
            if (GuardStateRepository.state.value.isTestAlarm) {
                disarmAndStop()
            }
        }
    }

    private fun triggerAlarm(isTest: Boolean, initialSavedVolume: Int? = null) {
        graceJob?.cancel()
        graceJob = null

        promoteToForeground(includeMediaPlayback = true)
        // Acquire alarm wake lock inside start() BEFORE releasing graceWakeLock so there is zero gap.
        alarmController.start(currentSettings, initialSavedVolume)
        releaseGraceWakeLock()
        showAlarmFullScreenNotification(isTest)
        startElapsedCounter()
        requestTileRefresh()
    }

    private fun startElapsedCounter() {
        elapsedJob?.cancel()
        elapsedJob = serviceScope.launch {
            var elapsed = 0
            GuardStateRepository.updateAlarmElapsed(0)
            while (isActive && GuardStateRepository.state.value.guardStatus == GuardStatus.ALARMING) {
                delay(1000L)
                elapsed += 1
                GuardStateRepository.updateAlarmElapsed(elapsed)
                alarmController.enforceMaxAlarmVolume()
            }
        }
    }

    private fun disarmAndStop() {
        val currentState = GuardStateRepository.state.value
        if (!currentState.isTestAlarm) {
            when (currentState.guardStatus) {
                GuardStatus.ALARMING -> recordLastEventIfPending(GuardEventOutcome.ALARM_DISARMED)
                GuardStatus.GRACE -> recordLastEventIfPending(GuardEventOutcome.GRACE_CANCELLED)
                else -> Unit
            }
            clearPersistedGuardState()
        }
        cancelTimers()
        GuardStateRepository.disarm()
        alarmController.stop()
        notificationManager.cancel(UnplugGuardApp.NOTIFICATION_ID_ALARM)
        requestTileRefresh()
        if (currentSettings.rearmOnPlugIn || currentSettings.autoArmOnScreenOff) {
            promoteToForeground(includeMediaPlayback = false)
            updateNotificationForState()
        } else {
            stopGuardService()
        }
    }

    private fun persistGuardState(status: GuardStatus, unplugTimestampMs: Long? = null) {
        UnplugGuardApp.appScope.launch {
            withContext(NonCancellable) {
                preferences.saveActiveGuardState(status, unplugTimestampMs)
            }
        }
    }

    private fun clearPersistedGuardState() {
        UnplugGuardApp.appScope.launch {
            withContext(NonCancellable) {
                preferences.clearActiveGuardState()
            }
        }
    }

    private fun recordLastEventIfPending(outcome: GuardEventOutcome) {
        val unplugTs = lastUnplugTimestampMs ?: return
        lastUnplugTimestampMs = null
        val durationSec = ((System.currentTimeMillis() - unplugTs) / 1000L).toInt().coerceAtLeast(0)
        val event = LastGuardEvent(
            timestampMs = unplugTs,
            outcome = outcome,
            durationSec = durationSec
        )
        UnplugGuardApp.appScope.launch {
            withContext(NonCancellable) {
                preferences.recordLastEvent(event)
            }
        }
    }

    private fun stopGuardService() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cancelTimers() {
        graceJob?.cancel()
        graceJob = null
        releaseGraceWakeLock()
        elapsedJob?.cancel()
        elapsedJob = null
        testAutoStopJob?.cancel()
        testAutoStopJob = null
    }

    private fun acquireGraceWakeLock(graceSec: Int) {
        try {
            if (graceWakeLock == null) {
                val powerManager = getSystemService(PowerManager::class.java)
                graceWakeLock = powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "UnplugGuard:GraceWakeLock"
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            val timeoutMs = ((graceSec.coerceAtLeast(1) + 5) * 1000L)
            graceWakeLock?.acquire(timeoutMs)
        } catch (_: Exception) {
        }
    }

    private fun releaseGraceWakeLock() {
        try {
            if (graceWakeLock?.isHeld == true) {
                graceWakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun updateNotificationForState() {
        notificationManager.notify(
            UnplugGuardApp.NOTIFICATION_ID_MONITORING,
            buildMonitoringNotification()
        )
    }

    private fun buildMonitoringNotification(): Notification {
        val state = GuardStateRepository.state.value
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val (title, text) = when (state.guardStatus) {
            GuardStatus.ARMED -> "UnplugGuard Armed" to "Watching charger (${state.batteryPct}%). Grace: ${currentSettings.graceSec}s."
            GuardStatus.GRACE -> "Charger Disconnected!" to "Alarm triggers in ${state.graceRemainingSec}s…"
            GuardStatus.ALARMING -> "ALARM ACTIVE" to if (state.isTestAlarm) "Running 3s test alarm…" else "Unlock to disarm UnplugGuard."
            GuardStatus.IDLE -> when {
                currentSettings.autoArmOnScreenOff && currentSettings.rearmOnPlugIn ->
                    "UnplugGuard Standby" to "Will auto-arm on plug-in or screen-off while charging."
                currentSettings.autoArmOnScreenOff ->
                    "UnplugGuard Standby" to "Will auto-arm when screen turns off while charging."
                currentSettings.rearmOnPlugIn ->
                    "UnplugGuard Standby" to "Will auto-arm when charger is plugged in."
                else ->
                    "UnplugGuard Idle" to "Tap to arm before leaving your phone unattended."
            }
        }

        val builder = NotificationCompat.Builder(this, UnplugGuardApp.CHANNEL_MONITORING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (state.guardStatus == GuardStatus.ARMED || state.guardStatus == GuardStatus.GRACE) {
            val disarmPending = PendingIntent.getActivity(
                this,
                1,
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Open to Disarm", disarmPending)
        }

        return builder.build()
    }

    private fun showAlarmFullScreenNotification(isTest: Boolean) {
        val alarmIntent = Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmActivity.EXTRA_IS_TEST, isTest)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            2,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }

        val builder = NotificationCompat.Builder(this, UnplugGuardApp.CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (isTest) "UnplugGuard Test Alarm" else "UNPLUG DETECTED!")
            .setContentText("Tap and verify identity to disarm alarm.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)

        if (canFullScreen) {
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        notificationManager.notify(UnplugGuardApp.NOTIFICATION_ID_ALARM, builder.build())
    }

    private fun requestTileRefresh() {
        try {
            TileService.requestListeningState(
                this,
                ComponentName(this, GuardTileService::class.java)
            )
        } catch (_: Exception) {
        }
    }

    companion object {
        const val ACTION_ARM = "com.unplugguard.app.action.ARM"
        const val ACTION_DISARM = "com.unplugguard.app.action.DISARM"
        const val ACTION_STANDBY = "com.unplugguard.app.action.STANDBY"
        const val ACTION_STOP_STANDBY = "com.unplugguard.app.action.STOP_STANDBY"
        const val ACTION_TEST_ALARM = "com.unplugguard.app.action.TEST_ALARM"
        const val ACTION_RESTORE = "com.unplugguard.app.action.RESTORE"

        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, GuardForegroundService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
