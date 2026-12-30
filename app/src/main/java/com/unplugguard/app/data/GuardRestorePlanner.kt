package com.unplugguard.app.data

sealed interface RestoreAction {
    data object ResumeAlarm : RestoreAction
    data class ResumeGrace(val remainingSec: Int) : RestoreAction
    data object TriggerAlarmNow : RestoreAction
    data class StartGraceNow(val graceSec: Int) : RestoreAction
    data object StayArmed : RestoreAction
    data object StayStandby : RestoreAction
    data object StopService : RestoreAction
}

/**
 * Pure-Kotlin planner deciding how GuardForegroundService should recover after
 * process death, reboot, or app update.
 */
object GuardRestorePlanner {

    fun plan(
        persistedStatus: GuardStatus,
        unplugTimestampMs: Long?,
        nowMs: Long,
        graceSec: Int,
        isPluggedIn: Boolean,
        autoArmOnScreenOff: Boolean,
        rearmOnPlugIn: Boolean
    ): RestoreAction = when (persistedStatus) {
        GuardStatus.ALARMING -> RestoreAction.ResumeAlarm

        GuardStatus.GRACE -> {
            val safeGrace = graceSec.coerceAtLeast(0)
            if (safeGrace == 0 || unplugTimestampMs == null || unplugTimestampMs <= 0L) {
                RestoreAction.TriggerAlarmNow
            } else {
                val elapsedMs = (nowMs - unplugTimestampMs).coerceAtLeast(0L)
                val graceMs = safeGrace * 1000L
                val remainingMs = graceMs - elapsedMs
                if (remainingMs <= 0L) {
                    RestoreAction.TriggerAlarmNow
                } else {
                    val remainingSec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                    RestoreAction.ResumeGrace(remainingSec)
                }
            }
        }

        GuardStatus.ARMED -> {
            if (isPluggedIn) {
                RestoreAction.StayArmed
            } else if (graceSec <= 0) {
                RestoreAction.TriggerAlarmNow
            } else {
                RestoreAction.StartGraceNow(graceSec)
            }
        }

        GuardStatus.IDLE -> {
            if (autoArmOnScreenOff || rearmOnPlugIn) {
                RestoreAction.StayStandby
            } else {
                RestoreAction.StopService
            }
        }
    }
}
