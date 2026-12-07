package com.bastion.kiosk.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** data-model.md Appearance: resolution and default. */
class AppearanceTest {
    @Test fun `system follows the device`() {
        assertTrue(Appearance.SYSTEM.isDark(systemDark = true))
        assertFalse(Appearance.SYSTEM.isDark(systemDark = false))
    }

    @Test fun `light is never dark`() {
        assertFalse(Appearance.LIGHT.isDark(systemDark = true))
        assertFalse(Appearance.LIGHT.isDark(systemDark = false))
    }

    @Test fun `dark is always dark`() {
        assertTrue(Appearance.DARK.isDark(systemDark = true))
        assertTrue(Appearance.DARK.isDark(systemDark = false))
    }

    @Test fun `a new config follows the system`() {
        assertEquals(Appearance.SYSTEM, KioskConfig().appearance)
    }
}
