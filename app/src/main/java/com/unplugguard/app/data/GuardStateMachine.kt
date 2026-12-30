package com.unplugguard.app.data

enum class GuardStatus {
    IDLE,
    ARMED,
    GRACE,
    ALARMING
}

sealed interface GuardEffect {
    data object None : GuardEffect
    data class StartGraceTimer(val graceSec: Int) : GuardEffect
    data object CancelGraceTimer : GuardEffect
    data object StartAlarm : GuardEffect
    data object StopAlarm : GuardEffect
}

data class TransitionOutcome(
    val previous: GuardStatus,
    val next: GuardStatus,
    val effects: List<GuardEffect> = emptyList()
)

/**
 * Pure Kotlin state machine for UnplugGuard transitions so every branch is
 * deterministically unit-testable on the JVM.
 */
class GuardStateMachine(initialStatus: GuardStatus = GuardStatus.IDLE) {

    var currentStatus: GuardStatus = initialStatus
        private set

    fun arm(isCharging: Boolean): TransitionOutcome {
        val prev = currentStatus
        if (prev == GuardStatus.IDLE && isCharging) {
            currentStatus = GuardStatus.ARMED
            return TransitionOutcome(prev, currentStatus)
        }
        return TransitionOutcome(prev, currentStatus)
    }

    fun onPowerDisconnected(graceSec: Int): TransitionOutcome {
        val prev = currentStatus
        if (prev != GuardStatus.ARMED) {
            return TransitionOutcome(prev, currentStatus)
        }
        return if (graceSec <= 0) {
            currentStatus = GuardStatus.ALARMING
            TransitionOutcome(prev, currentStatus, listOf(GuardEffect.StartAlarm))
        } else {
            currentStatus = GuardStatus.GRACE
            TransitionOutcome(prev, currentStatus, listOf(GuardEffect.StartGraceTimer(graceSec)))
        }
    }

    fun onPowerConnected(
        disarmOnReplug: Boolean,
        rearmOnPlugIn: Boolean = false
    ): TransitionOutcome {
        val prev = currentStatus
        // Never allow replugging to silence an already-active ALARMING state;
        // biometric/credential disarm is always required once the siren fires.
        if (prev == GuardStatus.GRACE && disarmOnReplug) {
            currentStatus = GuardStatus.ARMED
            return TransitionOutcome(prev, currentStatus, listOf(GuardEffect.CancelGraceTimer))
        }
        if (prev == GuardStatus.IDLE && rearmOnPlugIn) {
            currentStatus = GuardStatus.ARMED
            return TransitionOutcome(prev, currentStatus)
        }
        return TransitionOutcome(prev, currentStatus)
    }

    fun onGraceExpired(): TransitionOutcome {
        val prev = currentStatus
        if (prev != GuardStatus.GRACE) {
            return TransitionOutcome(prev, currentStatus)
        }
        currentStatus = GuardStatus.ALARMING
        return TransitionOutcome(prev, currentStatus, listOf(GuardEffect.StartAlarm))
    }

    fun onScreenOff(isCharging: Boolean, autoArmOnScreenOff: Boolean): TransitionOutcome {
        val prev = currentStatus
        if (prev == GuardStatus.IDLE && isCharging && autoArmOnScreenOff) {
            currentStatus = GuardStatus.ARMED
            return TransitionOutcome(prev, currentStatus)
        }
        return TransitionOutcome(prev, currentStatus)
    }

    fun startTestAlarm(): TransitionOutcome {
        val prev = currentStatus
        // Never allow Test Siren to override or disarm an active ARMED, GRACE, or ALARMING guard.
        if (prev != GuardStatus.IDLE) {
            return TransitionOutcome(prev, currentStatus)
        }
        currentStatus = GuardStatus.ALARMING
        return TransitionOutcome(prev, currentStatus, listOf(GuardEffect.StartAlarm))
    }

    /**
     * Triggered by a remote safe-word notification. Works even when unplugged (IDLE),
     * cancels any running grace countdown, and keeps an already-active real alarm ringing.
     */
    fun triggerRemoteAlarm(): TransitionOutcome {
        val prev = currentStatus
        val effects = when (prev) {
            GuardStatus.GRACE -> listOf(GuardEffect.CancelGraceTimer, GuardEffect.StartAlarm)
            GuardStatus.ALARMING -> emptyList()
            GuardStatus.IDLE, GuardStatus.ARMED -> listOf(GuardEffect.StartAlarm)
        }
        currentStatus = GuardStatus.ALARMING
        return TransitionOutcome(prev, currentStatus, effects)
    }

    fun disarm(): TransitionOutcome {
        val prev = currentStatus
        val effects = when (prev) {
            GuardStatus.GRACE -> listOf(GuardEffect.CancelGraceTimer)
            GuardStatus.ALARMING -> listOf(GuardEffect.StopAlarm)
            GuardStatus.IDLE, GuardStatus.ARMED -> emptyList()
        }
        currentStatus = GuardStatus.IDLE
        return TransitionOutcome(prev, currentStatus, effects)
    }

    fun restoreStatus(status: GuardStatus) {
        currentStatus = status
    }
}
