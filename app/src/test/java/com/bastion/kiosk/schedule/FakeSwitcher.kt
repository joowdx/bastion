package com.bastion.kiosk.schedule

import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.policy.SwitchSource

/** In-memory [KioskSwitcher]; [calls] has every start and stop with its source. */
class FakeSwitcher(var active: Boolean = false) : KioskSwitcher {
    val calls = mutableListOf<String>()
    var problems: List<StartProblem> = emptyList()
    var busy = false
    var owner = true
    var onSwitch: () -> Unit = {}

    override suspend fun isActive() = active
    override suspend fun isDeviceOwner() = owner
    override suspend fun startProblems() = problems
    override suspend fun start(source: SwitchSource): List<StartProblem>? {
        calls += "start:$source"
        onSwitch()
        if (busy) return null
        if (problems.isEmpty()) active = true
        return problems
    }
    override suspend fun stop(source: SwitchSource) {
        calls += "stop:$source"
        onSwitch()
        if (!busy) active = false
    }
}
