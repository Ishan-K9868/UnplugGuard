package com.unplugguard.app.data

/**
 * Pure-Kotlin helper for strict charger-connection detection.
 * Relies solely on BatteryManager.EXTRA_PLUGGED != 0 so stale
 * BATTERY_STATUS_CHARGING/FULL reports never allow arming while unplugged.
 */
object BatteryStateHelper {
    fun isPluggedIn(plugged: Int): Boolean = plugged != 0

    fun batteryPercentage(level: Int, scale: Int): Int =
        if (level >= 0 && scale > 0) (level * 100) / scale else 0
}
