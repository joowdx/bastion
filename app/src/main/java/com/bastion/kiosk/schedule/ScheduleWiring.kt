package com.bastion.kiosk.schedule

import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.policy.KioskController
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.policy.SwitchSource
import com.bastion.kiosk.ui.SessionAdminActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [KioskSwitcher] on the real controller: the same start and stop path as a manual switch (FR-014, FR-015). */
class ControllerSwitcher(
    private val controller: KioskController,
    private val store: KioskConfigStore,
) : KioskSwitcher {
    override suspend fun isActive() = store.state().active
    override suspend fun isDeviceOwner() = controller.isDeviceOwner()
    override suspend fun startProblems() = controller.startProblems()
    override suspend fun start(source: SwitchSource): List<StartProblem>? = controller.start(source)

    /**
     * 009 spec Edge Cases: a scheduled stop leaves an open admin screen open, as Stop kiosk there
     * does, so it passes the same leave action (007 contracts/kiosk-switch.md Callers).
     */
    override suspend fun stop(source: SwitchSource) {
        val adminOpen = withContext(Dispatchers.Main) { SessionAdminActivity.onScreen() != null }
        val leave: suspend () -> Unit = {
            (SessionAdminActivity.onScreen() ?: error("no session admin on screen")).stopLockTask()
        }
        controller.stop(source, leave.takeIf { adminOpen })
    }
}

/** [ScheduleStore] on KioskConfigStore. */
class StoreScheduleStore(private val store: KioskConfigStore) : ScheduleStore {
    override suspend fun config(): KioskConfig = store.config()
    override suspend fun scheduleState() = store.scheduleState()
    override suspend fun setHold(hold: ScheduleHold?) = store.setScheduleHold(hold)
    override suspend fun setSkipped(skipped: SkippedStart?) = store.setSkippedStart(skipped)
}
