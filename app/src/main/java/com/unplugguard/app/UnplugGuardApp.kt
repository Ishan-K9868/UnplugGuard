package com.unplugguard.app

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class UnplugGuardApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val monitoringChannel = NotificationChannel(
            CHANNEL_MONITORING,
            "Monitoring Status",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status while UnplugGuard is armed or watching for unplug events."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM,
            "Unplug Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Urgent full-screen alert triggered when your charger is disconnected while armed."
            setShowBadge(true)
            enableVibration(true)
            enableLights(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            // Takes effect only if the user grants Do Not Disturb access; alarm audio itself uses USAGE_ALARM.
            setBypassDnd(true)
            setSound(
                null,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        manager.createNotificationChannel(monitoringChannel)
        manager.createNotificationChannel(alarmChannel)
    }

    companion object {
        const val CHANNEL_MONITORING = "unplugguard_monitoring"
        const val CHANNEL_ALARM = "unplugguard_alarm"
        const val NOTIFICATION_ID_MONITORING = 1001
        const val NOTIFICATION_ID_ALARM = 1002

        /** Application-scoped serialized IO scope so critical DataStore writes outlive Service.onDestroy() in FIFO order. */
        val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    }
}
