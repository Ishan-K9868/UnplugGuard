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
        GuardEventOutcome.REPLUG_DISARMED -> "Last unplug: $timeLabel • replugged (${durationSec}s) • stayed armed"
    }

    fun formatLocalTime(): String =
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestampMs))
}

enum class DndAlarmStatus {
    ALLOWED,
    BLOCKED,
    UNKNOWN
}

data class PreSleepCheckResult(
    val graceIsInstant: Boolean,
    val batteryUnrestricted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val notificationsGranted: Boolean,
    val dndAlarmStatus: DndAlarmStatus,
    val alarmStreamReady: Boolean
) {
    val dndAllowsAlarms: Boolean
        get() = dndAlarmStatus == DndAlarmStatus.ALLOWED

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
        fun evaluateDndAlarmStatus(
            interruptionFilter: Int,
            priorityCategories: Int?,
            filterAll: Int,
            filterAlarms: Int,
            filterPriority: Int,
            filterUnknown: Int,
            priorityCategoryAlarmsFlag: Int
        ): DndAlarmStatus = when (interruptionFilter) {
            filterAll, filterAlarms -> DndAlarmStatus.ALLOWED
            filterPriority -> if (priorityCategories == null) {
                DndAlarmStatus.UNKNOWN
            } else if ((priorityCategories and priorityCategoryAlarmsFlag) != 0) {
                DndAlarmStatus.ALLOWED
            } else {
                DndAlarmStatus.BLOCKED
            }
            filterUnknown -> DndAlarmStatus.UNKNOWN
            else -> DndAlarmStatus.BLOCKED
        }
    }
}
