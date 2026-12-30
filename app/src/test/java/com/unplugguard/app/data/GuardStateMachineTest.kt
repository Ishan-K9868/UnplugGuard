package com.unplugguard.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardStateMachineTest {

    @Test
    fun fullLifecycle_idleToArmedToGraceToAlarmingToIdle() {
        val sm = GuardStateMachine()
        assertEquals(GuardStatus.IDLE, sm.currentStatus)

        val armOutcome = sm.arm(isCharging = true)
        assertEquals(GuardStatus.ARMED, armOutcome.next)
        assertTrue(armOutcome.effects.isEmpty())

        val unplugOutcome = sm.onPowerDisconnected(graceSec = 3)
        assertEquals(GuardStatus.GRACE, unplugOutcome.next)
        assertEquals(listOf(GuardEffect.StartGraceTimer(3)), unplugOutcome.effects)

        val expiredOutcome = sm.onGraceExpired()
        assertEquals(GuardStatus.ALARMING, expiredOutcome.next)
        assertEquals(listOf(GuardEffect.StartAlarm), expiredOutcome.effects)

        val disarmOutcome = sm.disarm()
        assertEquals(GuardStatus.IDLE, disarmOutcome.next)
        assertEquals(listOf(GuardEffect.StopAlarm), disarmOutcome.effects)
    }

    @Test
    fun zeroGrace_triggersAlarmImmediatelyOnUnplug() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)

        val unplugOutcome = sm.onPowerDisconnected(graceSec = 0)
        assertEquals(GuardStatus.ALARMING, unplugOutcome.next)
        assertEquals(listOf(GuardEffect.StartAlarm), unplugOutcome.effects)
    }

    @Test
    fun arm_whenUnplugged_staysIdle() {
        val sm = GuardStateMachine()
        val outcome = sm.arm(isCharging = false)
        assertEquals(GuardStatus.IDLE, outcome.next)
        assertTrue(outcome.effects.isEmpty())
    }

    @Test
    fun disarmOnReplug_enabled_cancelsGraceAndStaysArmed() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)
        sm.onPowerDisconnected(graceSec = 5)
        assertEquals(GuardStatus.GRACE, sm.currentStatus)

        val replugOutcome = sm.onPowerConnected(disarmOnReplug = true)
        assertEquals(GuardStatus.ARMED, replugOutcome.next)
        assertEquals(listOf(GuardEffect.CancelGraceTimer), replugOutcome.effects)

        // Late grace expiration must be ignored after returning to ARMED.
        val lateExpire = sm.onGraceExpired()
        assertEquals(GuardStatus.ARMED, lateExpire.next)
        assertTrue(lateExpire.effects.isEmpty())

        // A second unplug while still ARMED must start grace again.
        val secondUnplug = sm.onPowerDisconnected(graceSec = 5)
        assertEquals(GuardStatus.GRACE, secondUnplug.next)
        assertEquals(listOf(GuardEffect.StartGraceTimer(5)), secondUnplug.effects)
    }

    @Test
    fun disarmOnReplug_disabled_keepsGraceRunning() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)
        sm.onPowerDisconnected(graceSec = 3)

        val replugOutcome = sm.onPowerConnected(disarmOnReplug = false)
        assertEquals(GuardStatus.GRACE, replugOutcome.next)
        assertTrue(replugOutcome.effects.isEmpty())

        val expiredOutcome = sm.onGraceExpired()
        assertEquals(GuardStatus.ALARMING, expiredOutcome.next)
        assertEquals(listOf(GuardEffect.StartAlarm), expiredOutcome.effects)
    }

    @Test
    fun replugDuringAlarming_neverAutoDisarmsEvenWhenEnabled() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)
        sm.onPowerDisconnected(graceSec = 0)
        assertEquals(GuardStatus.ALARMING, sm.currentStatus)

        val replugOutcome = sm.onPowerConnected(disarmOnReplug = true)
        assertEquals(GuardStatus.ALARMING, replugOutcome.next)
        assertTrue(replugOutcome.effects.isEmpty())
    }

    @Test
    fun autoArmOnScreenOff_armsOnlyWhenChargingAndEnabledAndIdle() {
        val sm = GuardStateMachine()

        // Disabled -> stays IDLE
        val disabled = sm.onScreenOff(isCharging = true, autoArmOnScreenOff = false)
        assertEquals(GuardStatus.IDLE, disabled.next)

        // Unplugged -> stays IDLE even when enabled
        val unplugged = sm.onScreenOff(isCharging = false, autoArmOnScreenOff = true)
        assertEquals(GuardStatus.IDLE, unplugged.next)

        // Charging + enabled + IDLE -> ARMED
        val armed = sm.onScreenOff(isCharging = true, autoArmOnScreenOff = true)
        assertEquals(GuardStatus.ARMED, armed.next)

        // Screen off again while GRACE -> stays GRACE
        sm.onPowerDisconnected(graceSec = 3)
        val duringGrace = sm.onScreenOff(isCharging = true, autoArmOnScreenOff = true)
        assertEquals(GuardStatus.GRACE, duringGrace.next)
    }

    @Test
    fun disarmFromGrace_cancelsTimer() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)
        sm.onPowerDisconnected(graceSec = 3)

        val disarmOutcome = sm.disarm()
        assertEquals(GuardStatus.IDLE, disarmOutcome.next)
        assertEquals(listOf(GuardEffect.CancelGraceTimer), disarmOutcome.effects)
    }

    @Test
    fun startTestAlarm_allowedFromIdleOnly() {
        val sm = GuardStateMachine()
        val idleTest = sm.startTestAlarm()
        assertEquals(GuardStatus.ALARMING, idleTest.next)
        assertEquals(listOf(GuardEffect.StartAlarm), idleTest.effects)
        sm.disarm()

        sm.arm(isCharging = true)
        val armedTest = sm.startTestAlarm()
        assertEquals(GuardStatus.ARMED, armedTest.next)
        assertTrue(armedTest.effects.isEmpty())

        sm.onPowerDisconnected(graceSec = 3)
        val graceTest = sm.startTestAlarm()
        assertEquals(GuardStatus.GRACE, graceTest.next)
        assertTrue(graceTest.effects.isEmpty())
    }

    @Test
    fun rearmOnPlugIn_enabled_armsFromIdleAfterDisarm() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)
        sm.onPowerDisconnected(graceSec = 0)
        assertEquals(GuardStatus.ALARMING, sm.currentStatus)

        sm.disarm()
        assertEquals(GuardStatus.IDLE, sm.currentStatus)

        val replug = sm.onPowerConnected(disarmOnReplug = false, rearmOnPlugIn = true)
        assertEquals(GuardStatus.ARMED, replug.next)
        assertTrue(replug.effects.isEmpty())
    }

    @Test
    fun rearmOnPlugIn_disabled_staysIdleOnPlugIn() {
        val sm = GuardStateMachine()
        val plugIn = sm.onPowerConnected(disarmOnReplug = false, rearmOnPlugIn = false)
        assertEquals(GuardStatus.IDLE, plugIn.next)
        assertTrue(plugIn.effects.isEmpty())
    }

    @Test
    fun disarmOnReplug_winsDuringGraceEvenWhenRearmOnPlugInEnabled() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)
        sm.onPowerDisconnected(graceSec = 3)

        val replug = sm.onPowerConnected(disarmOnReplug = true, rearmOnPlugIn = true)
        assertEquals(GuardStatus.ARMED, replug.next)
        assertEquals(listOf(GuardEffect.CancelGraceTimer), replug.effects)
    }

    @Test
    fun rearmOnPlugIn_neverChangesAlarmingState() {
        val sm = GuardStateMachine()
        sm.arm(isCharging = true)
        sm.onPowerDisconnected(graceSec = 0)

        val replug = sm.onPowerConnected(disarmOnReplug = true, rearmOnPlugIn = true)
        assertEquals(GuardStatus.ALARMING, replug.next)
        assertTrue(replug.effects.isEmpty())
    }

    @Test
    fun restoreStatus_setsStatusDirectlyAndAllowsFollowUpTransitions() {
        val sm = GuardStateMachine()
        sm.restoreStatus(GuardStatus.ARMED)
        assertEquals(GuardStatus.ARMED, sm.currentStatus)

        val unplug = sm.onPowerDisconnected(graceSec = 0)
        assertEquals(GuardStatus.ALARMING, unplug.next)
        assertEquals(listOf(GuardEffect.StartAlarm), unplug.effects)

        sm.restoreStatus(GuardStatus.GRACE)
        val expire = sm.onGraceExpired()
        assertEquals(GuardStatus.ALARMING, expire.next)
        assertEquals(listOf(GuardEffect.StartAlarm), expire.effects)
    }

    @Test
    fun triggerRemoteAlarm_worksFromIdleArmedGraceAndKeepsAlarming() {
        val sm = GuardStateMachine()
        val fromIdle = sm.triggerRemoteAlarm()
        assertEquals(GuardStatus.ALARMING, fromIdle.next)
        assertEquals(listOf(GuardEffect.StartAlarm), fromIdle.effects)

        val whileAlarming = sm.triggerRemoteAlarm()
        assertEquals(GuardStatus.ALARMING, whileAlarming.next)
        assertTrue(whileAlarming.effects.isEmpty())

        sm.restoreStatus(GuardStatus.ARMED)
        val fromArmed = sm.triggerRemoteAlarm()
        assertEquals(GuardStatus.ALARMING, fromArmed.next)
        assertEquals(listOf(GuardEffect.StartAlarm), fromArmed.effects)

        sm.restoreStatus(GuardStatus.GRACE)
        val fromGrace = sm.triggerRemoteAlarm()
        assertEquals(GuardStatus.ALARMING, fromGrace.next)
        assertEquals(listOf(GuardEffect.CancelGraceTimer, GuardEffect.StartAlarm), fromGrace.effects)
    }
}
