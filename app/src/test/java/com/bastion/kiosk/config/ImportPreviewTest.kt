package com.bastion.kiosk.config

import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.schedule.KioskHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class ImportPreviewTest {
    private val self = "com.bastion.kiosk"
    private val installed = setOf("com.shop.menu", "com.shop.pay")
    private val pin = PinHasher.Hashed("h", "s")

    private fun preview(config: KioskConfig, pin: PinHasher.Hashed? = null) =
        ImportPreview.of(ConfigBundle(config, pin), self) { it in installed }

    private val single = KioskConfig(mode = KioskMode.SINGLE_APP, allowedPackages = listOf("com.shop.menu"))

    @Test fun `config passes through unchanged`() {
        assertEquals(single, preview(single).config)
    }

    @Test fun `pin replacement follows the file`() {
        assertTrue(preview(single, pin).replacesPin)
        assertFalse(preview(single).replacesPin)
    }

    @Test fun `only a file that replaces a set PIN needs the current one`() {
        assertTrue(preview(single, pin).needsCurrentPin(hasPin = true))
        assertFalse(preview(single, pin).needsCurrentPin(hasPin = false))
        assertFalse(preview(single).needsCurrentPin(hasPin = true))
    }

    @Test fun `the required apps make it startable`() {
        assertTrue(preview(single).startable)
        assertTrue(preview(KioskConfig(mode = KioskMode.MULTI_APP, allowedPackages = installed.toList())).startable)
    }

    @Test fun `single app with two apps or none is not startable`() {
        assertFalse(preview(single.copy(allowedPackages = installed.toList())).startable)
        assertFalse(preview(single.copy(allowedPackages = emptyList())).startable)
    }

    /** Same as KioskController.startProblems, which doesn't look at what is installed. */
    @Test fun `missing apps are listed in order and don't change startable`() {
        val p = preview(
            KioskConfig(
                mode = KioskMode.MULTI_APP,
                allowedPackages = listOf("com.gone.b", "com.shop.menu", "com.gone.a"),
            ),
        )
        assertEquals(listOf("com.gone.b", "com.gone.a"), p.missingApps)
        assertTrue(p.startable)
    }

    @Test fun `bastion and duplicates are dropped before checking`() {
        val p = preview(
            KioskConfig(
                mode = KioskMode.MULTI_APP,
                allowedPackages = listOf(self, "com.gone.a", "com.gone.a", "com.shop.pay"),
            ),
        )
        assertEquals(listOf("com.gone.a"), p.missingApps)
    }

    // --- 005: appearance (contracts/config-file-appearance.md) ---

    @Test fun `preview carries the file's appearance`() {
        for (a in Appearance.entries) {
            assertEquals(a, preview(single.copy(appearance = a)).config.appearance)
        }
    }

    @Test fun `a file without appearance previews as system`() {
        val text = ConfigCodec.encode(ConfigBundle(single.copy(appearance = Appearance.DARK), null))
            .lines().filterNot { it.startsWith("appearance=") }.joinToString("\n")
        val bundle = (ConfigCodec.decode(text) as DecodeResult.Ok).bundle
        assertEquals(Appearance.SYSTEM, ImportPreview.of(bundle, self) { it in installed }.config.appearance)
    }

    // --- 009: shade exit and kiosk hours ---

    @Test fun `preview carries the file's shade exit and kiosk hours`() {
        val hours = KioskHours(enabled = true, start = 22 * 60, end = 6 * 60, days = setOf(DayOfWeek.FRIDAY))
        val c = single.copy(shadeExit = true, kioskHours = hours)
        val bundle = (ConfigCodec.decode(ConfigCodec.encode(ConfigBundle(c, null))) as DecodeResult.Ok).bundle
        val p = ImportPreview.of(bundle, self) { it in installed }
        assertEquals(true, p.config.shadeExit)
        assertEquals(hours, p.config.kioskHours)
    }
}
