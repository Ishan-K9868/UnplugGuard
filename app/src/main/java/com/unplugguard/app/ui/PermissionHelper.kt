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
    val alarmMaxVolume: Int = 0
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

    fun isSamsungDevice(): Boolean =
        Build.MANUFACTURER.equals("samsung", ignoreCase = true)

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
        val alarmReady = alarmMax > 0 && !alarmMuted

        return PermissionStatus(
            notificationsGranted = notificationsOk,
            fullScreenIntentGranted = fullScreenOk,
            batteryUnrestricted = batteryOk,
            dndAlarmStatus = dndAlarmStatus,
            alarmStreamReady = alarmReady,
            alarmVolume = alarmVol,
            alarmMaxVolume = alarmMax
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

    fun appDetailsSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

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
