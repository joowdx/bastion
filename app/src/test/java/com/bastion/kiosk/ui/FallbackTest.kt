package com.bastion.kiosk.ui

import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.OnDeviceExit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 001 FR-016, FR-016a, FR-008b: which fallbacks clear by themselves, and what they say. */
class FallbackTest {
    private val combo = setOf(OnDeviceExit.COMBO)

    private fun clears(
        cause: FallbackCause,
        shownFor: String? = "app.a",
        mode: KioskMode = KioskMode.SINGLE_APP,
        pinned: String? = "app.a",
        launchable: Boolean = true,
        exits: Set<OnDeviceExit> = combo,
    ) = Fallback(cause, shownFor, "text").clears(mode, pinned, launchable, exits)

    @Test fun `no exit clears once an exit works again`() {
        assertFalse(clears(FallbackCause.NO_EXIT, exits = emptySet()))
        assertTrue(clears(FallbackCause.NO_EXIT, exits = combo))
        assertTrue(clears(FallbackCause.NO_EXIT, exits = setOf(OnDeviceExit.SHADE)))
    }

    @Test fun `no exit stays when only the pinned app changed`() {
        assertFalse(clears(FallbackCause.NO_EXIT, pinned = "app.b", exits = emptySet()))
    }

    @Test fun `no app clears once one is pinned`() {
        assertFalse(clears(FallbackCause.NO_APP, shownFor = null, pinned = null, launchable = false))
        assertTrue(clears(FallbackCause.NO_APP, shownFor = null))
    }

    @Test fun `an app that could not be opened clears once it can, or another is pinned`() {
        assertFalse(clears(FallbackCause.CANT_OPEN, launchable = false))
        assertTrue(clears(FallbackCause.CANT_OPEN, launchable = true))
        assertTrue(clears(FallbackCause.CANT_OPEN, pinned = "app.b", launchable = false))
    }

    @Test fun `an app that keeps stopping clears only for a different app`() {
        assertFalse(clears(FallbackCause.KEEPS_STOPPING))
        assertFalse(clears(FallbackCause.KEEPS_STOPPING, pinned = null, launchable = false))
        assertTrue(clears(FallbackCause.KEEPS_STOPPING, pinned = "app.b"))
    }

    @Test fun `every single-app fallback clears in multi-app mode`() {
        FallbackCause.entries.forEach {
            assertTrue(it.name, clears(it, mode = KioskMode.MULTI_APP, pinned = "app.a", launchable = false, exits = emptySet()))
        }
    }

    @Test fun `the no exit text fits what is turned on`() {
        val corner = " Tap the top-left corner 5 times to open the admin PIN."
        assertEquals(
            "No exit from the pinned app is turned on.$corner",
            Fallback.noExitText(shadeExitOn = false, comboOn = false),
        )
        assertEquals(
            "The exit key combo isn't working.$corner",
            Fallback.noExitText(shadeExitOn = false, comboOn = true),
        )
        listOf(true, false).forEach { comboOn ->
            assertEquals(
                "Exit from the notification shade isn't working.$corner",
                Fallback.noExitText(shadeExitOn = true, comboOn = comboOn),
            )
        }
    }
}
