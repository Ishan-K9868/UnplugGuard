package com.unplugguard.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.BatteryManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.unplugguard.app.data.GuardStateRepository
import com.unplugguard.app.data.GuardStatus
import com.unplugguard.app.ui.AlarmActivity
import com.unplugguard.app.ui.MainActivity

class GuardTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val state = GuardStateRepository.state.value

        when (state.guardStatus) {
            GuardStatus.ALARMING -> {
                val intent = Intent(this, AlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                launchActivityFromTile(intent, requestCode = 10)
            }

            GuardStatus.ARMED, GuardStatus.GRACE -> {
                // Require unlock if locked so nobody can disarm from the lock-screen Quick Panel.
                if (isLocked) {
                    unlockAndRun {
                        GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_DISARM)
                        refreshTile()
                    }
                } else {
                    GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_DISARM)
                    refreshTile()
                }
            }

            GuardStatus.IDLE -> {
                val chargingNow = checkIsChargingNow()
                if (chargingNow) {
                    GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_ARM)
                    refreshTile()
                } else {
                    val intent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    launchActivityFromTile(intent, requestCode = 11)
                }
            }
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchActivityFromTile(intent: Intent, requestCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun checkIsChargingNow(): Boolean {
        val sticky = ContextCompat.registerReceiver(
            this,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        ) ?: return GuardStateRepository.state.value.isCharging

        val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        return plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val status = GuardStateRepository.state.value.guardStatus
        val (tileState, subtitleText, iconRes) = when (status) {
            GuardStatus.ARMED -> Triple(Tile.STATE_ACTIVE, "Armed", android.R.drawable.ic_lock_lock)
            GuardStatus.GRACE -> Triple(Tile.STATE_ACTIVE, "Grace…", android.R.drawable.ic_lock_idle_alarm)
            GuardStatus.ALARMING -> Triple(Tile.STATE_ACTIVE, "ALARMING", android.R.drawable.ic_lock_idle_alarm)
            GuardStatus.IDLE -> Triple(Tile.STATE_INACTIVE, "Tap to arm", android.R.drawable.ic_lock_idle_charging)
        }
        tile.state = tileState
        tile.label = "UnplugGuard"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitleText
        }
        tile.icon = Icon.createWithResource(this, iconRes)
        tile.updateTile()
    }
}
