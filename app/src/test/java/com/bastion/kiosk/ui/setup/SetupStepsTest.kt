package com.bastion.kiosk.ui.setup

import com.bastion.kiosk.provision.SetupStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** data-model.md SetupStepIndex. */
class SetupStepsTest {
    @Test fun `numbered steps run 1 to 5`() {
        assertEquals(1, SetupSteps.indexOf(SetupStep.Prepare))
        assertEquals(2, SetupSteps.indexOf(SetupStep.Pair))
        assertEquals(3, SetupSteps.indexOf(SetupStep.Connect))
        assertEquals(4, SetupSteps.indexOf(SetupStep.Check))
        assertEquals(5, SetupSteps.indexOf(SetupStep.Provision))
    }

    @Test fun `end states have no number`() {
        assertNull(SetupSteps.indexOf(SetupStep.Done))
        assertNull(SetupSteps.indexOf(SetupStep.Failed))
        assertNull(SetupSteps.indexOf(SetupStep.Cancelled))
    }

    @Test fun `total is 5`() = assertEquals(5, SetupSteps.TOTAL)

    @Test fun `every step is covered`() {
        val numbered = SetupStep.entries.mapNotNull(SetupSteps::indexOf)
        assertEquals((1..SetupSteps.TOTAL).toList(), numbered)
    }
}
