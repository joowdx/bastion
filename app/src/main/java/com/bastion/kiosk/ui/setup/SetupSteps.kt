package com.bastion.kiosk.ui.setup

import com.bastion.kiosk.provision.SetupStep

/** The "Step N of 5" numbering of the setup flow (data-model.md SetupStepIndex). */
object SetupSteps {
    const val TOTAL = 5

    /** 1-based position of [step], or null for the end screens. */
    fun indexOf(step: SetupStep): Int? = when (step) {
        SetupStep.Prepare -> 1
        SetupStep.Pair -> 2
        SetupStep.Connect -> 3
        SetupStep.Check -> 4
        SetupStep.Provision -> 5
        SetupStep.Done, SetupStep.Failed, SetupStep.Cancelled -> null
    }
}
