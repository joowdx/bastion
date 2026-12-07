package com.bastion.kiosk.exit

/**
 * Keeps the shade exit's "Kiosk is on" notification in step with each plan KioskController
 * applies (009 T014, FR-002, FR-010). Every start, stop route and settings change applies a plan,
 * so every one of them goes through here.
 */
object ExitNotice {
    fun wanted(shadeExit: Boolean, active: Boolean): Boolean = active && shadeExit

    /**
     * Runs [applyPlan]. The notification is cancelled before a plan that doesn't want it, so a
     * failing plan can't leave it posted, and posted only after a plan that does, once lock task
     * lets the shade open.
     */
    suspend fun <T> around(
        notifier: ExitNotifier,
        shadeExit: Boolean,
        active: Boolean,
        applyPlan: suspend () -> T,
    ): T {
        val show = wanted(shadeExit, active)
        if (!show) notifier.hideExit()
        val result = applyPlan()
        if (show) notifier.showExit()
        return result
    }
}
