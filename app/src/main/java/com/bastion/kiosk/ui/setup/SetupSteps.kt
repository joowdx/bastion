package com.bastion.kiosk.ui.setup

import com.bastion.kiosk.provision.SetupMode
import com.bastion.kiosk.provision.SetupStep

/**
 * The "Step N of M" numbering of the setup flow (data-model.md SetupStepIndex): 5 steps for
 * self-provisioning, 4 for 006 "Set up app control".
 */
object SetupSteps {
    const val TOTAL = 5

    fun total(mode: SetupMode): Int = if (mode == SetupMode.APP_CONTROL) 4 else TOTAL

    /** 1-based position of [step] in [mode], or null for the end screens and other-mode steps. */
    fun indexOf(step: SetupStep, mode: SetupMode = SetupMode.OWNER): Int? = when (step) {
        SetupStep.Prepare -> 1
        SetupStep.Pair -> 2
        SetupStep.Connect -> 3
        SetupStep.Check -> if (mode == SetupMode.OWNER) 4 else null
        SetupStep.Provision -> if (mode == SetupMode.OWNER) 5 else null
        SetupStep.Grant -> if (mode == SetupMode.APP_CONTROL) 4 else null
        SetupStep.Done, SetupStep.Failed, SetupStep.Cancelled -> null
    }
}
