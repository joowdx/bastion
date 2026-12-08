package com.bastion.kiosk.ui.theme

import com.bastion.kiosk.provision.SetupStep
import com.bastion.kiosk.ui.admin.AdminCategory
import org.junit.Assert.assertEquals
import org.junit.Test

/** 010 data-model.md PageMotions (first matching rule wins). */
class PageMotionsTest {
    private val kiosk = AdminCategory.KIOSK
    private val about = AdminCategory.ABOUT

    @Test fun adminAnimationsOffIsAlwaysNone() {
        listOf(true, false).forEach { twoPane ->
            assertEquals(PageMotion.NONE, PageMotions.admin(null, kiosk, twoPane, animationsOn = false))
            assertEquals(PageMotion.NONE, PageMotions.admin(kiosk, null, twoPane, animationsOn = false))
            assertEquals(PageMotion.NONE, PageMotions.admin(kiosk, about, twoPane, animationsOn = false))
        }
    }

    @Test fun adminSameTargetIsNone() {
        assertEquals(PageMotion.NONE, PageMotions.admin(kiosk, kiosk, twoPane = false, animationsOn = true))
        assertEquals(PageMotion.NONE, PageMotions.admin(null, null, twoPane = false, animationsOn = true))
        assertEquals(PageMotion.NONE, PageMotions.admin(kiosk, kiosk, twoPane = true, animationsOn = true))
    }

    @Test fun adminTwoPaneAlwaysFades() {
        assertEquals(PageMotion.FADE, PageMotions.admin(kiosk, about, twoPane = true, animationsOn = true))
        assertEquals(PageMotion.FADE, PageMotions.admin(null, about, twoPane = true, animationsOn = true))
        assertEquals(PageMotion.FADE, PageMotions.admin(kiosk, null, twoPane = true, animationsOn = true))
    }

    @Test fun adminOnePaneOpenSlidesForwardAndCloseSlidesBack() {
        assertEquals(PageMotion.FORWARD, PageMotions.admin(null, kiosk, twoPane = false, animationsOn = true))
        assertEquals(PageMotion.BACK, PageMotions.admin(kiosk, null, twoPane = false, animationsOn = true))
    }

    @Test fun adminOnePanePageToPageFades() {
        assertEquals(PageMotion.FADE, PageMotions.admin(kiosk, about, twoPane = false, animationsOn = true))
    }

    @Test fun setupAnimationsOffIsNone() {
        assertEquals(PageMotion.NONE, PageMotions.setup(SetupStep.Prepare, SetupStep.Pair, animationsOn = false))
        assertEquals(PageMotion.NONE, PageMotions.setup(SetupStep.Check, SetupStep.Failed, animationsOn = false))
    }

    @Test fun setupSameStepIsNone() {
        SetupStep.entries.forEach { assertEquals(PageMotion.NONE, PageMotions.setup(it, it, animationsOn = true)) }
    }

    @Test fun setupFailedFadesBothWays() {
        assertEquals(PageMotion.FADE, PageMotions.setup(SetupStep.Check, SetupStep.Failed, animationsOn = true))
        assertEquals(PageMotion.FADE, PageMotions.setup(SetupStep.Failed, SetupStep.Prepare, animationsOn = true))
        assertEquals(PageMotion.FADE, PageMotions.setup(SetupStep.Failed, SetupStep.Check, animationsOn = true))
    }

    @Test fun setupLaterStepSlidesForward() {
        assertEquals(PageMotion.FORWARD, PageMotions.setup(SetupStep.Prepare, SetupStep.Pair, animationsOn = true))
        assertEquals(PageMotion.FORWARD, PageMotions.setup(SetupStep.Grant, SetupStep.Done, animationsOn = true))
    }

    @Test fun setupEarlierStepFades() {
        assertEquals(PageMotion.FADE, PageMotions.setup(SetupStep.Pair, SetupStep.Prepare, animationsOn = true))
        assertEquals(PageMotion.FADE, PageMotions.setup(SetupStep.Provision, SetupStep.Connect, animationsOn = true))
    }
}
