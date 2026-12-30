package com.unplugguard.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.unplugguard.app.UnplugGuardApp
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restores active guard state or standby modes after device reboot or app update.
 * Note: Android blocks BOOT_COMPLETED after a manual Force Stop until the user opens the app,
 * so MainActivity also triggers ACTION_RESTORE on launch.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        UnplugGuardApp.appScope.launch {
            try {
                if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    com.unplugguard.app.data.AppUpdater.cleanupDownloadedApk(appContext)
                }
                val preferences = GuardPreferences(appContext)
                val settings = preferences.settingsFlow.first()
                val persisted = preferences.persistedStateFlow.first()
                val shouldRestore = settings.autoArmOnScreenOff ||
                    settings.rearmOnPlugIn ||
                    persisted.status != GuardStatus.IDLE ||
                    persisted.savedAlarmVolume != null

                if (shouldRestore) {
                    try {
                        GuardForegroundService.sendAction(
                            appContext,
                            GuardForegroundService.ACTION_RESTORE
                        )
                    } catch (_: Exception) {
                        // Ignore background FGS start restrictions if any OEM policy blocks it.
                    }
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
