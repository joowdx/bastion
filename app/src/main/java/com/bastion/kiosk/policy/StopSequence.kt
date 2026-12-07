package com.bastion.kiosk.policy

/** The ordered steps of a kiosk stop (007 data-model.md StopStep). */
enum class StopStep(val logName: String) {
    /** Allowlist = Bastion only, so Android closes the kiosk apps' tasks. */
    CUT_KIOSK_APPS("cut-apps"),

    /** The session admin on screen calls stopLockTask(); its task is then the root, and stays. */
    LEAVE_LOCK_TASK("leave"),

    /** The full kiosk-off plan, exactly as before 007. */
    APPLY_OFF_PLAN("off-plan"),
}

/**
 * Stops kiosk without Android clearing the admin screen (007 research R2): cut the kiosk apps
 * first, then leave lock task from the one locked Bastion task, then apply the off plan.
 */
object StopSequence {
    fun steps(lockTaskActive: Boolean, hasLeaveAction: Boolean): List<StopStep> = buildList {
        if (lockTaskActive) add(StopStep.CUT_KIOSK_APPS)
        if (lockTaskActive && hasLeaveAction) add(StopStep.LEAVE_LOCK_TASK)
        add(StopStep.APPLY_OFF_PLAN)
    }

    /**
     * Runs [steps] in order. A failed cut skips the leave; a failed cut or leave still applies the
     * off plan, whose empty allowlist ends lock task as before (contracts/kiosk-switch.md failure
     * rule). Each step reports its name, or "<name> failed: …", through [log].
     */
    suspend fun run(
        steps: List<StopStep>,
        policy: KioskPolicy,
        self: String,
        leave: (suspend () -> Unit)?,
        applyOffPlan: suspend () -> Unit,
        log: (String) -> Unit,
    ) {
        var cutFailed = false
        for (step in steps) {
            when (step) {
                StopStep.CUT_KIOSK_APPS -> {
                    cutFailed = !attempt(step, log) { policy.setLockTaskPackages(listOf(self)) }
                }
                StopStep.LEAVE_LOCK_TASK -> {
                    if (!cutFailed && leave != null) attempt(step, log) { leave() }
                }
                StopStep.APPLY_OFF_PLAN -> {
                    applyOffPlan()
                    log(step.logName)
                }
            }
        }
    }

    private suspend fun attempt(step: StopStep, log: (String) -> Unit, block: suspend () -> Unit): Boolean =
        try {
            block()
            log(step.logName)
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            log("${step.logName} failed: ${e.javaClass.simpleName}")
            false
        }
}
