package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.appcontrol.AppControlSetup
import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.appcontrol.RunKind
import com.bastion.kiosk.appcontrol.RunPhase
import com.bastion.kiosk.appcontrol.RunProgress
import com.bastion.kiosk.appcontrol.StoredStatus
import com.bastion.kiosk.config.Hardening

/**
 * App control's state on the admin home (008 data-model.md HomeAppControl variants and priority;
 * contracts/admin-home-app-control.md). Since 011 only a Warning shows here, as a row above
 * Settings; run progress and waiting show in the kiosk dock. Only one variant applies at a time:
 * Running, then Waiting, then Warning, then None.
 */
sealed interface HomeAppControl {
    data object None : HomeAppControl
    data class Running(val progress: RunProgress) : HomeAppControl
    data class Waiting(val kind: RunKind) : HomeAppControl

    /** A problem, shown as one warning row that opens Hardening. */
    data class Warning(val text: String) : HomeAppControl {
        val opens: AdminCategory get() = AdminCategory.HARDENING
    }

    companion object {
        /** [active] is the kiosk state the home shows. */
        fun of(
            phase: RunPhase,
            status: StoredStatus,
            active: Boolean,
            setup: AppControlSetup,
            hardening: Hardening,
            text: AppControlText,
        ): HomeAppControl {
            val failure = status.failure
            return when {
                phase is RunPhase.Running -> Running(RunProgress.of(phase.kind, phase.step))
                phase is RunPhase.Waiting -> Waiting(phase.kind)
                failure != null ->
                    Warning(if (AppControlText.needsSetup(failure)) text.setupAgain() else text.failure(failure))
                !active && status.owed > 0 -> Warning(text.owed(status.owed))
                hardening.quietOtherApps && setup.supported && !setup.ready -> Warning(text.setupAgain())
                else -> None
            }
        }
    }
}
