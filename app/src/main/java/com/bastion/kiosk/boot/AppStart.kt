package com.bastion.kiosk.boot

enum class AppStartAction { RECONCILE_HOURS, REAPPLY, WAIT }

/** What Bastion does each time its process starts (001 research R10, 009 research R7). Pure. */
object AppStart {
    /** No boot decision is stored: a new install, or a damaged file that was replaced. */
    const val NEVER = -1

    /**
     * - This boot was decided: kiosk hours catch up on a change missed while the process was dead.
     * - Never decided: a replaced file says kiosk is off while its policies may still be on, so the
     *   plan for the stored state is applied again. On a new install that changes nothing.
     * - Otherwise the boot decision is still to come, and it handles kiosk hours itself.
     */
    fun decide(handledBoot: Int, bootCount: Int): AppStartAction = when (handledBoot) {
        bootCount -> AppStartAction.RECONCILE_HOURS
        NEVER -> AppStartAction.REAPPLY
        else -> AppStartAction.WAIT
    }
}
