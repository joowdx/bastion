package com.bastion.kiosk.config

import com.bastion.kiosk.auth.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun `installed required apps make it startable`() {
        assertTrue(preview(single).startable)
        assertTrue(preview(KioskConfig(mode = KioskMode.MULTI_APP, allowedPackages = installed.toList())).startable)
    }

    @Test fun `single app with two apps or none is not startable`() {
        assertFalse(preview(single.copy(allowedPackages = installed.toList())).startable)
        assertFalse(preview(single.copy(allowedPackages = emptyList())).startable)
    }

    @Test fun `missing apps are listed in order and block start`() {
        val p = preview(
            KioskConfig(
                mode = KioskMode.MULTI_APP,
                allowedPackages = listOf("com.gone.b", "com.shop.menu", "com.gone.a"),
            ),
        )
        assertEquals(listOf("com.gone.b", "com.gone.a"), p.missingApps)
        assertFalse(p.startable)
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
}
