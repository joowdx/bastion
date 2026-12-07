package com.bastion.kiosk.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-034, SC-004: every listed pair meets its WCAG minimum in both appearances. */
class PaletteContrastTest {
    @Test fun `dark pairs meet their minimum`() = check("dark", Palettes.Dark)

    @Test fun `light pairs meet their minimum`() = check("light", Palettes.Light)

    @Test fun `accent and error differ in each appearance`() {
        assertNotEquals(Palettes.Dark.accent, Palettes.Dark.error)
        assertNotEquals(Palettes.Light.accent, Palettes.Light.error)
    }

    @Test fun `ratio matches known values`() {
        assertEquals(21.0, contrastRatio(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(1.0, contrastRatio(0xFF777777, 0xFF777777), 0.001)
        assertEquals(contrastRatio(0xFF123456, 0xFFABCDEF), contrastRatio(0xFFABCDEF, 0xFF123456), 0.0)
    }

    private fun check(name: String, p: Palette) {
        val pairs = p.contrastPairs()
        assertTrue(pairs.size >= 10)
        val failing = pairs.filter { contrastRatio(it.foreground, it.background) < it.minimum }
            .map { "%s %s: %.2f < %.1f".format(name, it.name, contrastRatio(it.foreground, it.background), it.minimum) }
        assertTrue(failing.joinToString("\n"), failing.isEmpty())
    }
}
