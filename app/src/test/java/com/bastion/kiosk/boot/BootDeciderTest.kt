package com.bastion.kiosk.boot

import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.BootBehavior.ALWAYS_KIOSK
import com.bastion.kiosk.config.BootBehavior.OFF
import com.bastion.kiosk.config.BootBehavior.RESTORE_PREVIOUS
import org.junit.Assert.assertEquals
import org.junit.Test

class BootDeciderTest {
    private fun d(
        b: BootBehavior,
        last: Boolean,
        owner: Boolean = true,
        startable: Boolean = true,
        scheduled: Boolean? = null,
    ) = BootDecider.decide(b, last, owner, startable, scheduled)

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

    // 009 T027: kiosk hours decide the state after boot while they are on (FR-018).

    @Test fun `a schedule overrides every boot behaviour`() {
        for (b in BootBehavior.entries) for (last in listOf(true, false)) {
            assertEquals(BootAction.START_KIOSK, d(b, last, scheduled = true))
            assertEquals(BootAction.STAY_OFF, d(b, last, scheduled = false))
        }
    }

    @Test fun `no schedule keeps the boot behaviour`() {
        assertEquals(BootAction.START_KIOSK, d(ALWAYS_KIOSK, last = false, scheduled = null))
        assertEquals(BootAction.STAY_OFF, d(OFF, last = true, scheduled = null))
        assertEquals(BootAction.OPEN_ADMIN, d(ALWAYS_KIOSK, last = false, startable = false, scheduled = null))
    }

    @Test fun `an unstartable scheduled start stays off instead of opening admin`() {
        for (b in BootBehavior.entries) {
            assertEquals(BootAction.STAY_OFF, d(b, last = true, startable = false, scheduled = true))
        }
    }

    @Test fun `not device owner stays off even when scheduled`() {
        assertEquals(BootAction.STAY_OFF, d(ALWAYS_KIOSK, last = true, owner = false, scheduled = true))
    }
}
