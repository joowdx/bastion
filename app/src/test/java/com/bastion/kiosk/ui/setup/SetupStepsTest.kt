package com.bastion.kiosk.ui.setup

import com.bastion.kiosk.provision.SetupMode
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

    // --- 006 app-control mode: "Step N of 4" ---

    @Test fun `app control steps run 1 to 4`() {
        val m = SetupMode.APP_CONTROL
        assertEquals(1, SetupSteps.indexOf(SetupStep.Prepare, m))
        assertEquals(2, SetupSteps.indexOf(SetupStep.Pair, m))
        assertEquals(3, SetupSteps.indexOf(SetupStep.Connect, m))
        assertEquals(4, SetupSteps.indexOf(SetupStep.Grant, m))
        assertNull(SetupSteps.indexOf(SetupStep.Check, m))
        assertNull(SetupSteps.indexOf(SetupStep.Provision, m))
        assertEquals(4, SetupSteps.total(m))
        assertEquals(5, SetupSteps.total(SetupMode.OWNER))
    }

    @Test fun `owner mode never numbers grant`() = assertNull(SetupSteps.indexOf(SetupStep.Grant))

    @Test fun `every app control step is covered`() {
        val m = SetupMode.APP_CONTROL
        assertEquals((1..SetupSteps.total(m)).toList(), SetupStep.entries.mapNotNull { SetupSteps.indexOf(it, m) })
    }
}
