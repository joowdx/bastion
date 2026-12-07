package com.bastion.kiosk.schedule

import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.policy.KioskController
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.policy.SwitchSource

/** [KioskSwitcher] on the real controller: the same start and stop path as a manual switch (FR-014, FR-015). */
class ControllerSwitcher(
    private val controller: KioskController,
    private val store: KioskConfigStore,
) : KioskSwitcher {
    override suspend fun isActive() = store.state().active
    override suspend fun isDeviceOwner() = controller.isDeviceOwner()
    override suspend fun startProblems() = controller.startProblems()
    override suspend fun start(source: SwitchSource): List<StartProblem>? = controller.start(source)
    override suspend fun stop(source: SwitchSource) = controller.stop(source)
}

/** [ScheduleStore] on KioskConfigStore. */
class StoreScheduleStore(private val store: KioskConfigStore) : ScheduleStore {
    override suspend fun config(): KioskConfig = store.config()
    override suspend fun scheduleState() = store.scheduleState()
    override suspend fun setHold(hold: ScheduleHold?) = store.setScheduleHold(hold)
    override suspend fun setSkipped(skipped: SkippedStart?) = store.setSkippedStart(skipped)
}
