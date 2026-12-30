package com.unplugguard.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.unplugguard.app.UnplugGuardApp
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardSettings
import com.unplugguard.app.data.SafeWordDedupeTracker
import com.unplugguard.app.data.SafeWordMatcher
import com.unplugguard.app.ui.AlarmActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Watches notifications from ALL apps (including WhatsApp, SMS, and group chats)
 * strictly locally on-device when the user enables Remote Safe-Word Trigger.
 *
 * Zero data is ever stored or transmitted. Ignores UnplugGuard's own notifications,
 * ongoing notifications, group summaries, outgoing/self messages, and stale reposts.
 */
class GuardNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val initialLoadComplete = CompletableDeferred<Unit>()
    private val dedupeTracker = SafeWordDedupeTracker(maxEntries = 200)
    private lateinit var preferences: GuardPreferences

    @Volatile
    private var currentSettings = GuardSettings()
    @Volatile
    private var settingsLoaded = false
    @Volatile
    private var listenerConnectedAtMs = 0L
    @Volatile
    private var safeWordArmedAtMs = 0L

    override fun onCreate() {
        super.onCreate()
        preferences = GuardPreferences(applicationContext)
        serviceScope.launch {
            try {
                val loaded = preferences.settingsFlow.first()
                currentSettings = loaded
                if (loaded.safeWordEnabled && SafeWordMatcher.isConfigured(loaded.safeWord)) {
                    safeWordArmedAtMs = System.currentTimeMillis()
                }
            } catch (_: Exception) {
            } finally {
                settingsLoaded = true
                initialLoadComplete.complete(Unit)
            }
            preferences.settingsFlow.collect { settings ->
                val prev = currentSettings
                currentSettings = settings
                val becameArmed = (!prev.safeWordEnabled && settings.safeWordEnabled) ||
                    (SafeWordMatcher.normalize(prev.safeWord) != SafeWordMatcher.normalize(settings.safeWord))
                if (becameArmed && settings.safeWordEnabled && SafeWordMatcher.isConfigured(settings.safeWord)) {
                    safeWordArmedAtMs = System.currentTimeMillis()
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        listenerConnectedAtMs = System.currentTimeMillis()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!settingsLoaded) {
            serviceScope.launch {
                initialLoadComplete.await()
                inspectNotification(sbn)
            }
            return
        }
        inspectNotification(sbn)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun inspectNotification(sbn: StatusBarNotification) {
        val settings = currentSettings
        if (!settings.safeWordEnabled || !SafeWordMatcher.isConfigured(settings.safeWord)) {
            return
        }
        // Never self-trigger on UnplugGuard notifications.
        if (sbn.packageName == packageName) return
        // Ignore ongoing/persistent notifications and duplicate group summaries.
        val notification = sbn.notification ?: return
        if (sbn.isOngoing ||
            (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        ) {
            return
        }

        val (candidates, fromMessagingStyle) = extractCandidates(notification, sbn.postTime)
        val safeWord = settings.safeWord
        val nowMs = System.currentTimeMillis()
        val watermarkMs = if (listenerConnectedAtMs <= 0L) {
            0L // Fail closed until onListenerConnected() fires.
        } else {
            maxOf(listenerConnectedAtMs, safeWordArmedAtMs)
        }

        for ((text, timestampMs) in candidates) {
            if (!SafeWordMatcher.isFresh(timestampMs, watermarkMs, nowMs = nowMs)) continue
            if (!SafeWordMatcher.matches(safeWord, text)) continue
            if (!dedupeTracker.markIfNew(sbn.key, timestampMs, text)) continue
            if (!fromMessagingStyle &&
                !dedupeTracker.allowNonMessagingTrigger(sbn.key, text, nowMs)
            ) {
                continue
            }
            triggerRemoteAlarm()
            return
        }
    }

    private fun extractCandidates(
        notification: Notification,
        fallbackPostTimeMs: Long
    ): Pair<List<Pair<String, Long>>, Boolean> {
        val results = mutableListOf<Pair<String, Long>>()
        var sawSelfMessage = false

        // Safely parse MessagingStyle using AndroidX's public extractor (API 26-37 safe).
        val messagingStyle = try {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        } catch (_: Exception) {
            null
        }

        if (messagingStyle != null) {
            val selfUser = messagingStyle.user
            for (msg in messagingStyle.messages) {
                if (isSelfMessage(msg, selfUser)) {
                    sawSelfMessage = true
                    continue
                }
                val msgText = try {
                    msg.text?.toString().orEmpty()
                } catch (_: Exception) {
                    ""
                }
                if (msgText.isBlank()) continue
                val ts = msg.timestamp.takeIf { it > 0L } ?: fallbackPostTimeMs
                results += msgText to ts
            }
            // Do not fall back to EXTRA_TEXT if we filtered out an own/self reply.
            if (results.isNotEmpty() || sawSelfMessage) {
                return results to true
            }
        }

        // Fallback for non-MessagingStyle notifications (SMS apps, generic apps, email, etc.).
        val extras = notification.extras ?: return results to false
        val text = try {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (text.isNotBlank()) {
            results += text to fallbackPostTimeMs
        }
        val bigText = try {
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (bigText.isNotBlank() && bigText != text) {
            results += bigText to fallbackPostTimeMs
        }
        return results to false
    }

    private fun isSelfMessage(
        msg: NotificationCompat.MessagingStyle.Message,
        selfUser: Person?
    ): Boolean {
        if (selfUser == null) return false
        // In Android's MessagingStyle API, a null sender Person denotes the local device user (inline reply).
        val sender = msg.person ?: return true
        val selfKey = selfUser.key
        val senderKey = sender.key
        if (!selfKey.isNullOrBlank() && !senderKey.isNullOrBlank()) {
            return selfKey == senderKey
        }
        val selfUri = selfUser.uri
        val senderUri = sender.uri
        if (!selfUri.isNullOrBlank() && !senderUri.isNullOrBlank()) {
            return selfUri == senderUri
        }
        val selfName = selfUser.name?.toString()?.trim().orEmpty()
        val senderName = sender.name?.toString()?.trim().orEmpty()
        return selfName.isNotEmpty() && selfName.equals(senderName, ignoreCase = true)
    }

    private fun triggerRemoteAlarm() {
        try {
            GuardForegroundService.sendAction(
                applicationContext,
                GuardForegroundService.ACTION_REMOTE_ALARM
            )
        } catch (_: Exception) {
            // Do NOT silently mutate GuardStateRepository to ALARMING without audio.
            // Post an urgent full-screen alert notification so tapping it enters foreground and fires the alarm.
            postFallbackAlarmNotification()
        }
    }

    private fun postFallbackAlarmNotification() {
        try {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val alarmIntent = Intent(this, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(AlarmActivity.EXTRA_REMOTE_TRIGGER, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                3,
                alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                nm.canUseFullScreenIntent()
            } else {
                true
            }
            val builder = NotificationCompat.Builder(this, UnplugGuardApp.CHANNEL_ALARM)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("SAFE-WORD ALARM TRIGGERED!")
                .setContentText("Tap immediately to launch UnplugGuard alarm.")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pendingIntent)
            if (canFullScreen) {
                builder.setFullScreenIntent(pendingIntent, true)
            }
            nm.notify(UnplugGuardApp.NOTIFICATION_ID_ALARM, builder.build())
        } catch (_: Exception) {
        }
    }
}
