package com.unplugguard.app.data

import java.text.DateFormat
import java.util.Date

enum class GuardEventOutcome {
    ALARM_DISARMED,
    GRACE_CANCELLED,
    REPLUG_DISARMED
}

data class LastGuardEvent(
    val timestampMs: Long,
    val outcome: GuardEventOutcome,
    val durationSec: Int
) {
    fun formatSummary(timeLabel: String): String = when (outcome) {
        GuardEventOutcome.ALARM_DISARMED -> "Last unplug: $timeLabel • disarmed in ${durationSec}s"
        GuardEventOutcome.GRACE_CANCELLED -> "Last unplug: $timeLabel • cancelled in ${durationSec}s"
        GuardEventOutcome.REPLUG_DISARMED -> "Last unplug: $timeLabel • replugged (${durationSec}s)"
    }

    fun formatLocalTime(): String =
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestampMs))
}

data class PreSleepCheckResult(
    val graceIsInstant: Boolean,
    val batteryUnrestricted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val notificationsGranted: Boolean,
    val dndAllowsAlarms: Boolean,
    val alarmStreamReady: Boolean
) {
    val readyCount: Int
        get() = listOf(
            graceIsInstant,
            batteryUnrestricted,
            fullScreenIntentGranted,
            notificationsGranted,
            dndAllowsAlarms,
            alarmStreamReady
        ).count { it }

    val totalCount: Int = 6

    val allReady: Boolean
        get() = readyCount == totalCount

    companion object {
        fun evaluateDndAllowsAlarms(
            interruptionFilter: Int,
            priorityCategories: Int,
            filterAll: Int,
            filterAlarms: Int,
            filterPriority: Int,
            priorityCategoryAlarmsFlag: Int
        ): Boolean = when (interruptionFilter) {
            filterAll, filterAlarms -> true
            filterPriority -> (priorityCategories and priorityCategoryAlarmsFlag) != 0
            else -> false
        }
    }
}
