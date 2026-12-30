package com.unplugguard.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GuardUiState(
    val isCharging: Boolean = false,
    val batteryPct: Int = 0,
    val guardStatus: GuardStatus = GuardStatus.IDLE,
    val graceRemainingSec: Int = 0,
    val alarmElapsedSec: Int = 0,
    val isTestAlarm: Boolean = false,
    val maxProtectionEnabled: Boolean = false
)

object GuardStateRepository {

    private val lock = Any()
    private val stateMachine = GuardStateMachine(GuardStatus.IDLE)

    private val _state = MutableStateFlow(GuardUiState())
    val state: StateFlow<GuardUiState> = _state.asStateFlow()

    fun updateBattery(isCharging: Boolean, batteryPct: Int) {
        _state.update { it.copy(isCharging = isCharging, batteryPct = batteryPct.coerceIn(0, 100)) }
    }

    fun updateMaxProtection(enabled: Boolean) {
        _state.update { it.copy(maxProtectionEnabled = enabled) }
    }

    fun arm(): TransitionOutcome = synchronized(lock) {
        val outcome = stateMachine.arm(_state.value.isCharging)
        if (outcome.previous != outcome.next) {
            _state.update {
                it.copy(
                    guardStatus = outcome.next,
                    graceRemainingSec = 0,
                    alarmElapsedSec = 0,
                    isTestAlarm = false
                )
            }
        }
        outcome
    }

    fun onPowerDisconnected(graceSec: Int): TransitionOutcome = synchronized(lock) {
        _state.update { it.copy(isCharging = false) }
        val outcome = stateMachine.onPowerDisconnected(graceSec)
        if (outcome.previous != outcome.next) {
            _state.update {
                it.copy(
                    guardStatus = outcome.next,
                    graceRemainingSec = if (outcome.next == GuardStatus.GRACE) graceSec else 0,
                    alarmElapsedSec = if (outcome.next == GuardStatus.ALARMING) 0 else it.alarmElapsedSec,
                    isTestAlarm = false
                )
            }
        }
        outcome
    }

    fun onPowerConnected(
        disarmOnReplug: Boolean,
        rearmOnPlugIn: Boolean = false
    ): TransitionOutcome = synchronized(lock) {
        _state.update { it.copy(isCharging = true) }
        val outcome = stateMachine.onPowerConnected(disarmOnReplug, rearmOnPlugIn)
        _state.update {
            it.copy(
                guardStatus = outcome.next,
                graceRemainingSec = if (outcome.next == GuardStatus.IDLE || outcome.next == GuardStatus.ARMED) {
                    0
                } else {
                    it.graceRemainingSec
                }
            )
        }
        outcome
    }

    fun onGraceExpired(): TransitionOutcome = synchronized(lock) {
        val outcome = stateMachine.onGraceExpired()
        if (outcome.previous != outcome.next) {
            _state.update {
                it.copy(
                    guardStatus = outcome.next,
                    graceRemainingSec = 0,
                    alarmElapsedSec = if (outcome.next == GuardStatus.ALARMING) 0 else it.alarmElapsedSec,
                    isTestAlarm = false
                )
            }
        }
        outcome
    }

    fun onScreenOff(autoArmOnScreenOff: Boolean): TransitionOutcome = synchronized(lock) {
        val outcome = stateMachine.onScreenOff(_state.value.isCharging, autoArmOnScreenOff)
        _state.update { it.copy(guardStatus = outcome.next) }
        outcome
    }

    fun startTestAlarm(): TransitionOutcome = synchronized(lock) {
        val outcome = stateMachine.startTestAlarm()
        if (outcome.previous == GuardStatus.IDLE && outcome.next == GuardStatus.ALARMING) {
            _state.update {
                it.copy(
                    guardStatus = outcome.next,
                    graceRemainingSec = 0,
                    alarmElapsedSec = 0,
                    isTestAlarm = true
                )
            }
        }
        outcome
    }

    fun triggerRemoteAlarm(): TransitionOutcome = synchronized(lock) {
        val outcome = stateMachine.triggerRemoteAlarm()
        _state.update {
            it.copy(
                guardStatus = outcome.next,
                graceRemainingSec = 0,
                alarmElapsedSec = if (outcome.previous != GuardStatus.ALARMING) 0 else it.alarmElapsedSec,
                isTestAlarm = false // Always promote to a real alarm requiring authentication.
            )
        }
        outcome
    }

    fun disarm(): TransitionOutcome = synchronized(lock) {
        val outcome = stateMachine.disarm()
        _state.update {
            it.copy(
                guardStatus = outcome.next,
                graceRemainingSec = 0,
                alarmElapsedSec = 0,
                isTestAlarm = false
            )
        }
        outcome
    }

    fun restoreStatus(status: GuardStatus, graceRemainingSec: Int = 0) = synchronized(lock) {
        stateMachine.restoreStatus(status)
        _state.update {
            it.copy(
                guardStatus = status,
                graceRemainingSec = graceRemainingSec.coerceAtLeast(0),
                isTestAlarm = false
            )
        }
    }

    fun updateGraceRemaining(seconds: Int) {
        _state.update { it.copy(graceRemainingSec = seconds.coerceAtLeast(0)) }
    }

    fun updateAlarmElapsed(seconds: Int) {
        _state.update { it.copy(alarmElapsedSec = seconds.coerceAtLeast(0)) }
    }
}
