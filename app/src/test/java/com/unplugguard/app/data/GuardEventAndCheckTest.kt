package com.unplugguard.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardEventAndCheckTest {

    @Test
    fun lastGuardEvent_formatsAllOutcomesClearly() {
        val alarm = LastGuardEvent(1000L, GuardEventOutcome.ALARM_DISARMED, durationSec = 8)
        assertEquals(
            "Last unplug: 02:41 AM • disarmed in 8s",
            alarm.formatSummary("02:41 AM")
        )

        val cancelled = LastGuardEvent(1000L, GuardEventOutcome.GRACE_CANCELLED, durationSec = 2)
        assertEquals(
            "Last unplug: 02:41 AM • cancelled in 2s",
            cancelled.formatSummary("02:41 AM")
        )

        val replugged = LastGuardEvent(1000L, GuardEventOutcome.REPLUG_DISARMED, durationSec = 1)
        assertEquals(
            "Last unplug: 02:41 AM • replugged (1s) • stayed armed",
            replugged.formatSummary("02:41 AM")
        )
    }

    @Test
    fun preSleepCheckResult_countsReadinessCorrectly() {
        val allGood = PreSleepCheckResult(
            graceIsInstant = true,
            batteryUnrestricted = true,
            fullScreenIntentGranted = true,
            notificationsGranted = true,
            dndAlarmStatus = DndAlarmStatus.ALLOWED,
            alarmStreamReady = true
        )
        assertTrue(allGood.allReady)
        assertEquals(6, allGood.readyCount)
        assertEquals(6, allGood.totalCount)

        val missingTwo = allGood.copy(graceIsInstant = false, dndAlarmStatus = DndAlarmStatus.BLOCKED)
        assertFalse(missingTwo.allReady)
        assertEquals(4, missingTwo.readyCount)

        val unknownDnd = allGood.copy(dndAlarmStatus = DndAlarmStatus.UNKNOWN)
        assertFalse(unknownDnd.allReady)
        assertEquals(5, unknownDnd.readyCount)
    }

    @Test
    fun dndEvaluation_handlesAllFilterModes() {
        val all = 1
        val priority = 2
        val none = 3
        val alarms = 4
        val unknown = 0
        val alarmFlag = 0x20

        assertEquals(
            DndAlarmStatus.ALLOWED,
            PreSleepCheckResult.evaluateDndAlarmStatus(all, 0, all, alarms, priority, unknown, alarmFlag)
        )
        assertEquals(
            DndAlarmStatus.ALLOWED,
            PreSleepCheckResult.evaluateDndAlarmStatus(alarms, 0, all, alarms, priority, unknown, alarmFlag)
        )
        assertEquals(
            DndAlarmStatus.BLOCKED,
            PreSleepCheckResult.evaluateDndAlarmStatus(none, alarmFlag, all, alarms, priority, unknown, alarmFlag)
        )
        assertEquals(
            DndAlarmStatus.BLOCKED,
            PreSleepCheckResult.evaluateDndAlarmStatus(priority, 0, all, alarms, priority, unknown, alarmFlag)
        )
        assertEquals(
            DndAlarmStatus.ALLOWED,
            PreSleepCheckResult.evaluateDndAlarmStatus(priority, alarmFlag, all, alarms, priority, unknown, alarmFlag)
        )
        assertEquals(
            DndAlarmStatus.UNKNOWN,
            PreSleepCheckResult.evaluateDndAlarmStatus(priority, null, all, alarms, priority, unknown, alarmFlag)
        )
        assertEquals(
            DndAlarmStatus.UNKNOWN,
            PreSleepCheckResult.evaluateDndAlarmStatus(unknown, alarmFlag, all, alarms, priority, unknown, alarmFlag)
        )
    }
}
