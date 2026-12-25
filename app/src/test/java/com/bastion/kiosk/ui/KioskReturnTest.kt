package com.bastion.kiosk.ui

import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.OnDeviceExit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 007 research R3: when leaving a session screen brings the pinned app forward. */
class KioskReturnTest {
    private val single = KioskMode.SINGLE_APP
    private val multi = KioskMode.MULTI_APP

    @Test fun `any working on-device exit lets the pinned app come forward`() {
        OnDeviceExit.entries.forEach {
            assertTrue(KioskReturn.bringsAppForward(true, single, fallbackShowing = false, exits = setOf(it)))
        }
    }

    @Test fun `with no on-device exit left the pinned app never comes forward`() {
        assertFalse(KioskReturn.bringsAppForward(true, single, fallbackShowing = false, exits = emptySet()))
        assertFalse(KioskReturn.bringsAppForward(true, single, fallbackShowing = true, exits = emptySet()))
    }

    @Test fun `a fallback on the kiosk home stays in charge`() {
        assertFalse(KioskReturn.bringsAppForward(true, single, fallbackShowing = true, exits = setOf(OnDeviceExit.COMBO)))
    }

    @Test fun `multi-app goes back to the grid`() {
        assertFalse(KioskReturn.bringsAppForward(true, multi, fallbackShowing = false, exits = emptySet()))
        assertFalse(KioskReturn.bringsAppForward(true, multi, fallbackShowing = false, exits = setOf(OnDeviceExit.SHADE)))
    }

    @Test fun `with kiosk off the pinned app stays where it is`() {
        assertFalse(KioskReturn.bringsAppForward(false, single, fallbackShowing = false, exits = setOf(OnDeviceExit.COMBO)))
    }
}
