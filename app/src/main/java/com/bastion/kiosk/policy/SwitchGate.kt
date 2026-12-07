package com.bastion.kiosk.policy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which kiosk switch is running (007 data-model.md KioskSwitch). In memory only. */
enum class KioskSwitch { IDLE, STARTING, STOPPING }

/** Lets one start or stop run at a time; a call made while one runs is dropped, not queued. */
class SwitchGate {
    private val _state = MutableStateFlow(KioskSwitch.IDLE)
    val state: StateFlow<KioskSwitch> = _state.asStateFlow()

    /** Moves from IDLE to [kind]; false, with no change, if another switch is running. */
    fun tryBegin(kind: KioskSwitch): Boolean {
        require(kind != KioskSwitch.IDLE) { "IDLE is not a switch" }
        return _state.compareAndSet(KioskSwitch.IDLE, kind)
    }

    /** Always returns to IDLE; call it in `finally`. */
    fun end() {
        _state.value = KioskSwitch.IDLE
    }
}
