package com.bastion.kiosk.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a checklist row's button goes (005 FR-036, SC-005). Widths in dp at density 1. */
class StatusRowLayoutTest {
    /** A 360dp phone: 32 of screen margin and 40 of row padding are gone. */
    private val phone = 288
    private val tablet = 600

    private fun below(row: Int, button: Int, text: Int) =
        statusActionBelow(row, button, text, iconWidth = 24, gap = 16, minText = 160)

    @Test fun wideButtonOnAPhoneGoesUnderTheText() {
        assertTrue("Developer options", below(phone, button = 170, text = 270))
        assertTrue("Open settings", below(phone, button = 142, text = 420))
    }

    @Test fun sameRowOnATabletKeepsTheButtonAtTheRight() {
        assertFalse(below(tablet, button = 170, text = 270))
    }

    @Test fun limitIsTheMinimumTextWidth() {
        val button = 100
        val exact = 24 + 16 + 160 + 16 + button
        assertFalse(below(exact, button, text = 300))
        assertTrue(below(exact - 1, button, text = 300))
    }

    @Test fun shortTextThatFitsOnOneLineKeepsItsButtonBesideIt() {
        // "Admin PIN" with "Change" on a phone has 132 left and needs 80.
        assertFalse(below(phone, button = 100, text = 80))
        assertFalse("exactly fits", below(phone, button = 100, text = 132))
        assertTrue("one short", below(phone, button = 100, text = 133))
    }

    @Test fun buttonWiderThanTheRowGoesUnderEvenShortText() {
        assertTrue(below(phone, button = 340, text = 80))
    }
}
