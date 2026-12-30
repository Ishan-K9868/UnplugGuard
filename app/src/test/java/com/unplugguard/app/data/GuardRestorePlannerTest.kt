package com.unplugguard.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class GuardRestorePlannerTest {

    @Test
    fun alarming_alwaysResumesAlarmEvenIfPluggedIn() {
        val action = GuardRestorePlanner.plan(
            persistedStatus = GuardStatus.ALARMING,
            unplugTimestampMs = 1_000L,
            nowMs = 60_000L,
            graceSec = 5,
            isPluggedIn = true,
            autoArmOnScreenOff = false,
            rearmOnPlugIn = false
        )
        assertEquals(RestoreAction.ResumeAlarm, action)
    }

    @Test
    fun grace_resumesRemainingSecondsWhenTimeLeft() {
        val action = GuardRestorePlanner.plan(
            persistedStatus = GuardStatus.GRACE,
            unplugTimestampMs = 10_000L,
            nowMs = 12_200L,
            graceSec = 5,
            isPluggedIn = false,
            autoArmOnScreenOff = false,
            rearmOnPlugIn = false
        )
        assertEquals(RestoreAction.ResumeGrace(remainingSec = 3), action)
    }

    @Test
    fun grace_triggersAlarmImmediatelyWhenElapsedOrMissingTimestampOrZeroGrace() {
        assertEquals(
            RestoreAction.TriggerAlarmNow,
            GuardRestorePlanner.plan(GuardStatus.GRACE, 1_000L, 6_000L, 5, false, false, false)
        )
        assertEquals(
            RestoreAction.TriggerAlarmNow,
            GuardRestorePlanner.plan(GuardStatus.GRACE, null, 6_000L, 5, false, false, false)
        )
        assertEquals(
            RestoreAction.TriggerAlarmNow,
            GuardRestorePlanner.plan(GuardStatus.GRACE, 5_500L, 6_000L, 0, false, false, false)
        )
    }

    @Test
    fun armed_handlesPluggedAndUnpluggedRecovery() {
        assertEquals(
            RestoreAction.StayArmed,
            GuardRestorePlanner.plan(GuardStatus.ARMED, null, 10_000L, 3, true, false, false)
        )
        assertEquals(
            RestoreAction.TriggerAlarmNow,
            GuardRestorePlanner.plan(GuardStatus.ARMED, null, 10_000L, 0, false, false, false)
        )
        assertEquals(
            RestoreAction.StartGraceNow(graceSec = 3),
            GuardRestorePlanner.plan(GuardStatus.ARMED, null, 10_000L, 3, false, false, false)
        )
    }

    @Test
    fun idle_staysInStandbyOnlyWhenAutoArmOrRearmEnabled() {
        assertEquals(
            RestoreAction.StayStandby,
            GuardRestorePlanner.plan(GuardStatus.IDLE, null, 10_000L, 3, false, true, false)
        )
        assertEquals(
            RestoreAction.StayStandby,
            GuardRestorePlanner.plan(GuardStatus.IDLE, null, 10_000L, 3, false, false, true)
        )
        assertEquals(
            RestoreAction.StopService,
            GuardRestorePlanner.plan(GuardStatus.IDLE, null, 10_000L, 3, true, false, false)
        )
    }
}
