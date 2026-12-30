package com.unplugguard.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.unplugguard.app.data.DndAlarmStatus
import com.unplugguard.app.data.PreSleepCheckResult

data class PermissionStatus(
    val notificationsGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val batteryUnrestricted: Boolean,
    val dndAlarmStatus: DndAlarmStatus = DndAlarmStatus.UNKNOWN,
    val alarmStreamReady: Boolean = true,
    val alarmVolume: Int = 0,
    val alarmMaxVolume: Int = 0,
    val alarmVolumeFixed: Boolean = false,
    val isDeviceSecure: Boolean = true,
    val hasVibrator: Boolean = true,
    val hasFlash: Boolean = true,
    val notificationAccessGranted: Boolean = false
) {
    val allGranted: Boolean
        get() = notificationsGranted && fullScreenIntentGranted && batteryUnrestricted

    fun toPreSleepResult(graceSec: Int): PreSleepCheckResult = PreSleepCheckResult(
        graceIsInstant = graceSec == 0,
        batteryUnrestricted = batteryUnrestricted,
        fullScreenIntentGranted = fullScreenIntentGranted,
        notificationsGranted = notificationsGranted,
        dndAlarmStatus = dndAlarmStatus,
        alarmStreamReady = alarmStreamReady
    )
}

object PermissionHelper {

    @Volatile
    private var cachedHasVibrator: Boolean? = null
    @Volatile
    private var cachedHasFlash: Boolean? = null

    fun isSamsungDevice(): Boolean =
        Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    fun isNotificationListenerEnabled(context: Context): Boolean = try {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val expected = android.content.ComponentName(
            context,
            com.unplugguard.app.service.GuardNotificationListenerService::class.java
        )
        enabled.split(':').any { entry ->
            android.content.ComponentName.unflattenFromString(entry.trim()) == expected
        }
    } catch (_: Exception) {
        false
    }

    fun checkStatus(context: Context): PermissionStatus {
        val notificationsOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val fullScreenOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager?.canUseFullScreenIntent() ?: true
        } else {
            true
        }

        val batteryOk = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true

        val dndAlarmStatus = try {
            val filter = notificationManager?.currentInterruptionFilter
                ?: NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            val priorityCategories = if (filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
                try {
                    notificationManager?.notificationPolicy?.priorityCategories
                } catch (_: SecurityException) {
                    null
                }
            } else {
                0
            }
            PreSleepCheckResult.evaluateDndAlarmStatus(
                interruptionFilter = filter,
                priorityCategories = priorityCategories,
                filterAll = NotificationManager.INTERRUPTION_FILTER_ALL,
                filterAlarms = NotificationManager.INTERRUPTION_FILTER_ALARMS,
                filterPriority = NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                filterUnknown = NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
                priorityCategoryAlarmsFlag = NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS
            )
        } catch (_: Exception) {
            DndAlarmStatus.UNKNOWN
        }

        val audioManager = context.getSystemService(AudioManager::class.java)
        val alarmMax = try {
            audioManager?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 0
        } catch (_: Exception) {
            0
        }
        val alarmVol = try {
            audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 0
        } catch (_: Exception) {
            0
        }
        val alarmMuted = try {
            audioManager?.isStreamMute(AudioManager.STREAM_ALARM) ?: false
        } catch (_: Exception) {
            false
        }
        val volumeFixed = try {
            audioManager?.isVolumeFixed == true
        } catch (_: Exception) {
            false
        }
        val alarmReady = alarmMax > 0 && !alarmMuted && !(volumeFixed && alarmVol == 0)

        val isSecure = try {
            context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
        } catch (_: Exception) {
            false
        }

        val hasVibrator = cachedHasVibrator ?: try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(android.os.Vibrator::class.java)
            }
            (vib?.hasVibrator() == true).also { cachedHasVibrator = it }
        } catch (_: Exception) {
            false
        }

        val hasFlash = cachedHasFlash ?: try {
            val cm = context.getSystemService(android.hardware.camera2.CameraManager::class.java)
            (cm?.cameraIdList?.any { id ->
                cm.getCameraCharacteristics(id)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } == true).also { cachedHasFlash = it }
        } catch (_: Exception) {
            false
        }

        val notifAccessOk = isNotificationListenerEnabled(context)

        return PermissionStatus(
            notificationsGranted = notificationsOk,
            fullScreenIntentGranted = fullScreenOk,
            batteryUnrestricted = batteryOk,
            dndAlarmStatus = dndAlarmStatus,
            alarmStreamReady = alarmReady,
            alarmVolume = alarmVol,
            alarmMaxVolume = alarmMax,
            alarmVolumeFixed = volumeFixed,
            isDeviceSecure = isSecure,
            hasVibrator = hasVibrator,
            hasFlash = hasFlash,
            notificationAccessGranted = notifAccessOk
        )
    }

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun fullScreenIntentSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            notificationSettingsIntent(context)
        }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizationsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun batteryOptimizationListIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun dndSettingsIntent(): Intent =
        Intent("android.settings.ZEN_MODE_PRIORITY_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun soundSettingsIntent(): Intent =
        Intent(Settings.ACTION_SOUND_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun securitySettingsIntent(): Intent =
        Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun notificationListenerSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun appDetailsSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun unknownSourcesSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            appDetailsSettingsIntent(context)
        }

    fun runFullSelfTest(
        context: Context,
        settings: com.unplugguard.app.data.GuardSettings,
        status: PermissionStatus
    ): com.unplugguard.app.data.SelfTestReport {
        val items = mutableListOf<com.unplugguard.app.data.SelfTestItem>()

        items += if (settings.graceSec == 0) {
            com.unplugguard.app.data.SelfTestItem(
                id = "grace",
                title = "Instant Trigger (0s)",
                detail = "Siren fires immediately when the cable is pulled",
                severity = com.unplugguard.app.data.SelfTestSeverity.PASS
            )
        } else {
            com.unplugguard.app.data.SelfTestItem(
                id = "grace",
                title = "Instant Trigger (0s)",
                detail = "Currently ${settings.graceSec}s delay before siren fires",
                severity = com.unplugguard.app.data.SelfTestSeverity.WARN,
                fixLabel = "Set 0s",
                fixAction = com.unplugguard.app.data.SelfTestFixAction.ENABLE_ZERO_GRACE
            )
        }

        items += if (settings.maxProtection) {
            com.unplugguard.app.data.SelfTestItem(
                id = "max_protection",
                title = "Max Protection Mode",
                detail = "Auto re-arm, 0s grace, strobe, vibrate & auth-to-disarm locked ON",
                severity = com.unplugguard.app.data.SelfTestSeverity.PASS
            )
        } else {
            com.unplugguard.app.data.SelfTestItem(
                id = "max_protection",
                title = "Max Protection Mode",
                detail = "Turn ON to lock strict rules and require fingerprint/PIN to disarm",
                severity = com.unplugguard.app.data.SelfTestSeverity.WARN,
                fixLabel = "Enable",
                fixAction = com.unplugguard.app.data.SelfTestFixAction.ENABLE_MAX_PROTECTION
            )
        }

        items += com.unplugguard.app.data.SelfTestItem(
            id = "battery",
            title = "Unrestricted Battery",
            detail = if (status.batteryUnrestricted) {
                "Exempt from battery optimization"
            } else if (isSamsungDevice()) {
                "Set Unrestricted + Never auto sleeping apps in Device care"
            } else {
                "OS may kill background watch while sleeping"
            },
            severity = if (status.batteryUnrestricted) {
                com.unplugguard.app.data.SelfTestSeverity.PASS
            } else {
                com.unplugguard.app.data.SelfTestSeverity.FAIL
            },
            fixLabel = "Fix",
            fixAction = com.unplugguard.app.data.SelfTestFixAction.FIX_BATTERY
        )

        items += com.unplugguard.app.data.SelfTestItem(
            id = "fsi",
            title = "Full-Screen Alarm Alert",
            detail = if (status.fullScreenIntentGranted) {
                "Can wake display directly over the lock screen"
            } else {
                "Denied — alarm may show as a banner instead of full screen"
            },
            severity = if (status.fullScreenIntentGranted) {
                com.unplugguard.app.data.SelfTestSeverity.PASS
            } else {
                com.unplugguard.app.data.SelfTestSeverity.FAIL
            },
            fixLabel = "Allow",
            fixAction = com.unplugguard.app.data.SelfTestFixAction.FIX_FULL_SCREEN
        )

        items += com.unplugguard.app.data.SelfTestItem(
            id = "notifications",
            title = "Notifications Permission",
            detail = if (status.notificationsGranted) {
                "Persistent watch and alarm alerts allowed"
            } else {
                "Denied — Android won't show alarm alerts"
            },
            severity = if (status.notificationsGranted) {
                com.unplugguard.app.data.SelfTestSeverity.PASS
            } else {
                com.unplugguard.app.data.SelfTestSeverity.FAIL
            },
            fixLabel = "Allow",
            fixAction = com.unplugguard.app.data.SelfTestFixAction.FIX_NOTIFICATIONS
        )

        items += when (status.dndAlarmStatus) {
            DndAlarmStatus.ALLOWED -> com.unplugguard.app.data.SelfTestItem(
                id = "dnd",
                title = "DND / Sleep Mode Alarms",
                detail = "Alarm stream rings over Silent, Vibrate & standard DND",
                severity = com.unplugguard.app.data.SelfTestSeverity.PASS
            )
            DndAlarmStatus.BLOCKED -> com.unplugguard.app.data.SelfTestItem(
                id = "dnd",
                title = "DND / Sleep Mode Alarms",
                detail = "Total Silence or DND blocks alarms — allow Alarms in DND settings",
                severity = com.unplugguard.app.data.SelfTestSeverity.FAIL,
                fixLabel = "Open",
                fixAction = com.unplugguard.app.data.SelfTestFixAction.FIX_DND
            )
            DndAlarmStatus.UNKNOWN -> com.unplugguard.app.data.SelfTestItem(
                id = "dnd",
                title = "DND / Sleep Mode Alarms",
                detail = "Couldn't read DND policy automatically — verify Alarms are allowed",
                severity = com.unplugguard.app.data.SelfTestSeverity.WARN,
                fixLabel = "Open",
                fixAction = com.unplugguard.app.data.SelfTestFixAction.FIX_DND
            )
        }

        val volText = if (status.alarmMaxVolume > 0) {
            "Current ${status.alarmVolume}/${status.alarmMaxVolume} • locks to max on trigger"
        } else {
            "Alarm stream max volume reported as 0"
        }
        items += com.unplugguard.app.data.SelfTestItem(
            id = "alarm_stream",
            title = "Alarm Audio Stream",
            detail = when {
                !status.alarmStreamReady && status.alarmVolumeFixed -> "Fixed-volume alarm stream is at 0"
                !status.alarmStreamReady -> "Stream appears muted — check Sound settings"
                status.alarmVolume == 0 -> "Alarm volume is currently 0 — relies on runtime max-volume lock"
                else -> volText
            },
            severity = when {
                !status.alarmStreamReady -> com.unplugguard.app.data.SelfTestSeverity.FAIL
                status.alarmVolume == 0 -> com.unplugguard.app.data.SelfTestSeverity.WARN
                else -> com.unplugguard.app.data.SelfTestSeverity.PASS
            },
            fixLabel = "Check",
            fixAction = com.unplugguard.app.data.SelfTestFixAction.FIX_ALARM_STREAM
        )

        items += com.unplugguard.app.data.SelfTestItem(
            id = "vibrator",
            title = "Vibration Hardware",
            detail = if (status.hasVibrator) "Motor ready (tagged USAGE_ALARM)" else "No vibrator detected on this device",
            severity = if (status.hasVibrator) {
                com.unplugguard.app.data.SelfTestSeverity.PASS
            } else {
                com.unplugguard.app.data.SelfTestSeverity.WARN
            }
        )

        items += com.unplugguard.app.data.SelfTestItem(
            id = "flash",
            title = "Flashlight Strobe Hardware",
            detail = if (status.hasFlash) "Camera flash available for strobe" else "No camera flash detected",
            severity = if (status.hasFlash) {
                com.unplugguard.app.data.SelfTestSeverity.PASS
            } else {
                com.unplugguard.app.data.SelfTestSeverity.WARN
            }
        )

        items += if (status.isDeviceSecure) {
            com.unplugguard.app.data.SelfTestItem(
                id = "lock_auth",
                title = "Screen Lock / Disarm Auth",
                detail = "Device secured — biometric or PIN required to disarm",
                severity = com.unplugguard.app.data.SelfTestSeverity.PASS
            )
        } else {
            com.unplugguard.app.data.SelfTestItem(
                id = "lock_auth",
                title = "Screen Lock / Disarm Auth",
                detail = "No PIN/pattern/biometric set — anyone could stop the alarm",
                severity = com.unplugguard.app.data.SelfTestSeverity.FAIL,
                fixLabel = "Set Lock",
                fixAction = com.unplugguard.app.data.SelfTestFixAction.OPEN_LOCK_SETTINGS
            )
        }

        val safeWordConfigured = com.unplugguard.app.data.SafeWordMatcher.isConfigured(settings.safeWord)
        items += when {
            settings.safeWordEnabled && safeWordConfigured && status.notificationAccessGranted ->
                com.unplugguard.app.data.SelfTestItem(
                    id = "safe_word",
                    title = "Remote Safe-Word Trigger",
                    detail = "Listening locally on all app notifications (exact match)",
                    severity = com.unplugguard.app.data.SelfTestSeverity.PASS
                )
            settings.safeWordEnabled && safeWordConfigured && !status.notificationAccessGranted ->
                com.unplugguard.app.data.SelfTestItem(
                    id = "safe_word",
                    title = "Remote Safe-Word Trigger",
                    detail = "Notification Access denied — allow restricted settings in App Info, then enable",
                    severity = com.unplugguard.app.data.SelfTestSeverity.FAIL,
                    fixLabel = "Allow",
                    fixAction = com.unplugguard.app.data.SelfTestFixAction.FIX_NOTIFICATION_ACCESS
                )
            settings.safeWordEnabled && !safeWordConfigured ->
                com.unplugguard.app.data.SelfTestItem(
                    id = "safe_word",
                    title = "Remote Safe-Word Trigger",
                    detail = "Enabled but no safe word saved yet — set one in Settings",
                    severity = com.unplugguard.app.data.SelfTestSeverity.WARN
                )
            else ->
                com.unplugguard.app.data.SelfTestItem(
                    id = "safe_word",
                    title = "Remote Safe-Word Trigger",
                    detail = "Optional — disabled (turn on in Settings anytime)",
                    severity = com.unplugguard.app.data.SelfTestSeverity.PASS
                )
        }

        return com.unplugguard.app.data.SelfTestReport(items)
    }

    fun launchSafely(context: Context, primary: Intent, fallback: Intent? = null) {
        try {
            context.startActivity(primary)
        } catch (_: Exception) {
            fallback?.let {
                try {
                    context.startActivity(it)
                } catch (_: Exception) {
                }
            }
        }
    }
}
