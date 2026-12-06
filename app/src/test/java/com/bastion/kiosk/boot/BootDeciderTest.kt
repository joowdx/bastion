package com.bastion.kiosk.boot

import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.BootBehavior.ALWAYS_KIOSK
import com.bastion.kiosk.config.BootBehavior.OFF
import com.bastion.kiosk.config.BootBehavior.RESTORE_PREVIOUS
import org.junit.Assert.assertEquals
import org.junit.Test

class BootDeciderTest {
    private fun d(b: BootBehavior, last: Boolean, owner: Boolean = true, startable: Boolean = true) =
        BootDecider.decide(b, last, owner, startable)

    @Test fun `always kiosk starts whatever the previous state`() {
        assertEquals(BootAction.START_KIOSK, d(ALWAYS_KIOSK, last = false))
        assertEquals(BootAction.START_KIOSK, d(ALWAYS_KIOSK, last = true))
    }

    @Test fun `restore previous follows the last state`() {
        assertEquals(BootAction.START_KIOSK, d(RESTORE_PREVIOUS, last = true))
        assertEquals(BootAction.STAY_OFF, d(RESTORE_PREVIOUS, last = false))
    }

    @Test fun `off never starts`() {
        assertEquals(BootAction.STAY_OFF, d(OFF, last = true))
        assertEquals(BootAction.STAY_OFF, d(OFF, last = false))
    }

    @Test fun `not device owner never starts`() {
        for (b in BootBehavior.entries) for (last in listOf(true, false)) {
            assertEquals(BootAction.STAY_OFF, d(b, last, owner = false))
        }
    }

    @Test fun `unstartable config opens admin instead of a dead end`() {
        assertEquals(BootAction.OPEN_ADMIN, d(ALWAYS_KIOSK, last = false, startable = false))
        assertEquals(BootAction.OPEN_ADMIN, d(RESTORE_PREVIOUS, last = true, startable = false))
        assertEquals(BootAction.STAY_OFF, d(RESTORE_PREVIOUS, last = false, startable = false))
    }
}
