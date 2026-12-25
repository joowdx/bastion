package com.bastion.kiosk.boot

import org.junit.Assert.assertEquals
import org.junit.Test

class AppStartTest {
    @Test fun `a boot already decided lets kiosk hours catch up`() {
        assertEquals(AppStartAction.RECONCILE_HOURS, AppStart.decide(handledBoot = 7, bootCount = 7))
    }

    @Test fun `a boot not decided yet is left to the boot decision`() {
        assertEquals(AppStartAction.WAIT, AppStart.decide(handledBoot = 6, bootCount = 7))
    }

    @Test fun `with nothing stored the plan is applied again, which lifts a lost kiosk`() {
        assertEquals(AppStartAction.REAPPLY, AppStart.decide(AppStart.NEVER, bootCount = 7))
    }
}
