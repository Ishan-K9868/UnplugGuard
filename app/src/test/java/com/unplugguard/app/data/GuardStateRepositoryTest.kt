package com.unplugguard.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GuardStateRepositoryTest {

    @Before
    fun setUp() {
        GuardStateRepository.disarm()
        GuardStateRepository.updateBattery(isCharging = false, batteryPct = 50)
    }

    @After
    fun tearDown() {
        GuardStateRepository.disarm()
    }

    @Test
    fun startTestAlarm_rejectedWhenRealAlarmActive_doesNotSetIsTestAlarm() {
        GuardStateRepository.updateBattery(isCharging = true, batteryPct = 80)
        GuardStateRepository.arm()
        GuardStateRepository.onPowerDisconnected(graceSec = 0)
        assertEquals(GuardStatus.ALARMING, GuardStateRepository.state.value.guardStatus)
        assertFalse(GuardStateRepository.state.value.isTestAlarm)

        val rejected = GuardStateRepository.startTestAlarm()
        assertEquals(GuardStatus.ALARMING, rejected.previous)
        assertEquals(GuardStatus.ALARMING, rejected.next)
        assertFalse(GuardStateRepository.state.value.isTestAlarm)
    }

    @Test
    fun startTestAlarm_allowedFromIdle_andNotCorruptedByRejectedArmOrDisconnect() {
        val started = GuardStateRepository.startTestAlarm()
        assertEquals(GuardStatus.IDLE, started.previous)
        assertEquals(GuardStatus.ALARMING, started.next)
        assertTrue(GuardStateRepository.state.value.isTestAlarm)

        GuardStateRepository.arm()
        assertTrue(GuardStateRepository.state.value.isTestAlarm)
        GuardStateRepository.onPowerDisconnected(graceSec = 0)
        assertTrue(GuardStateRepository.state.value.isTestAlarm)
    }

    @Test
    fun onPowerConnected_replugDuringGrace_clearsGraceRemainingAndStaysArmed() {
        GuardStateRepository.updateBattery(isCharging = true, batteryPct = 80)
        GuardStateRepository.arm()
        GuardStateRepository.onPowerDisconnected(graceSec = 5)
        assertEquals(GuardStatus.GRACE, GuardStateRepository.state.value.guardStatus)
        assertEquals(5, GuardStateRepository.state.value.graceRemainingSec)

        val replug = GuardStateRepository.onPowerConnected(disarmOnReplug = true)
        assertEquals(GuardStatus.ARMED, replug.next)
        assertEquals(0, GuardStateRepository.state.value.graceRemainingSec)
    }

    @Test
    fun triggerRemoteAlarm_promotesTestAlarmToRealAlarm() {
        GuardStateRepository.startTestAlarm()
        assertTrue(GuardStateRepository.state.value.isTestAlarm)

        val remote = GuardStateRepository.triggerRemoteAlarm()
        assertEquals(GuardStatus.ALARMING, remote.next)
        assertFalse(GuardStateRepository.state.value.isTestAlarm)
    }
}
