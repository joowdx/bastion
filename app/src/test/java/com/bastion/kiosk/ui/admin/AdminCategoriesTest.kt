package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.config.Appearance
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.schedule.KioskHours
import com.bastion.kiosk.ui.admin.AdminCategory.ABOUT
import com.bastion.kiosk.ui.admin.AdminCategory.DISPLAY
import com.bastion.kiosk.ui.admin.AdminCategory.HARDENING
import com.bastion.kiosk.ui.admin.AdminCategory.KIOSK
import com.bastion.kiosk.ui.admin.AdminCategory.KNOX
import com.bastion.kiosk.ui.admin.AdminCategory.STARTUP
import com.bastion.kiosk.ui.admin.AdminCategory.TRANSFER
import com.bastion.kiosk.ui.admin.AdminCategory.UPDATES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** data-model.md AdminCategory and "SummaryInput → summary". */
class AdminCategoriesTest {
    private val labels = mapOf("com.shop.menu" to "Menu", "com.shop.pay" to "Pay")

    private fun input(
        config: KioskConfig = KioskConfig(),
        installed: String? = "0.6.0",
        update: String? = null,
        knox: KnoxStatus = KnoxStatus.NOT_ACTIVATED,
    ) = SummaryInput(config, installed, update, knox) { labels[it] ?: it }

    private fun summary(c: AdminCategory, i: SummaryInput = input()) = AdminCategories.summary(c, i)

    @Test fun `categories are in display order with their titles`() {
        assertEquals(listOf(KIOSK, DISPLAY, STARTUP, HARDENING, TRANSFER, UPDATES, KNOX, ABOUT), AdminCategory.entries)
        assertEquals(
            listOf("Kiosk", "Display", "Startup", "Hardening", "Backup & transfer", "Updates", "Samsung Knox", "About"),
            AdminCategory.entries.map { it.title },
        )
        assertEquals(AdminCategory.entries.size, AdminCategory.entries.map { it.icon }.toSet().size)
    }

    @Test fun `knox shows only when available`() {
        assertEquals(AdminCategory.entries - KNOX, AdminCategories.visible(knoxAvailable = false))
        assertEquals(AdminCategory.entries, AdminCategories.visible(knoxAvailable = true))
    }

    @Test fun `kiosk summary for single app`() {
        val none = KioskConfig(mode = KioskMode.SINGLE_APP, allowedPackages = emptyList())
        assertEquals("Single app · No app chosen", summary(KIOSK, input(none)))
        val one = none.copy(allowedPackages = listOf("com.shop.menu"))
        assertEquals("Single app · Menu", summary(KIOSK, input(one)))
    }

    @Test fun `kiosk summary for multi-app counts apps`() {
        val multi = KioskConfig(mode = KioskMode.MULTI_APP)
        assertEquals("Multi-app · No apps chosen", summary(KIOSK, input(multi.copy(allowedPackages = emptyList()))))
        assertEquals("Multi-app · 1 app", summary(KIOSK, input(multi.copy(allowedPackages = listOf("com.shop.menu")))))
        assertEquals(
            "Multi-app · 3 apps",
            summary(KIOSK, input(multi.copy(allowedPackages = listOf("a.b", "c.d", "e.f")))),
        )
    }

    @Test fun `display summary combines appearance and bars`() {
        assertEquals("System · Full screen", summary(DISPLAY, input(KioskConfig(fullScreen = true))))
        assertEquals(
            "Dark · Status bar shown",
            summary(DISPLAY, input(KioskConfig(appearance = Appearance.DARK, fullScreen = false, statusBar = true))),
        )
        assertEquals(
            "Light · Status bar hidden",
            summary(DISPLAY, input(KioskConfig(appearance = Appearance.LIGHT, fullScreen = false, statusBar = false))),
        )
    }

    @Test fun `startup summary is the boot behaviour label`() {
        assertEquals("Always start kiosk", summary(STARTUP, input(KioskConfig(bootBehavior = BootBehavior.ALWAYS_KIOSK))))
        assertEquals("Restore previous state", summary(STARTUP, input(KioskConfig(bootBehavior = BootBehavior.RESTORE_PREVIOUS))))
        assertEquals("Start normally", summary(STARTUP, input(KioskConfig(bootBehavior = BootBehavior.OFF))))
    }

    @Test fun `startup summary names kiosk hours while they are on`() {
        val hours = KioskHours(enabled = true)
        assertEquals(
            "Kiosk hours · Mon–Fri, 08:00–18:00",
            summary(STARTUP, input(KioskConfig(bootBehavior = BootBehavior.OFF, kioskHours = hours))),
        )
        val night = KioskHours(true, 22 * 60, 6 * 60, setOf(java.time.DayOfWeek.FRIDAY))
        assertEquals("Kiosk hours · Fri, 22:00–06:00 (next day)", summary(STARTUP, input(KioskConfig(kioskHours = night))))
        assertEquals(
            "Kiosk hours · Mon–Fri, 8:00 AM–6:00 PM",
            summary(STARTUP, input(KioskConfig(kioskHours = hours)).copy(is24Hour = false)),
        )
        // Off: the boot behaviour again.
        assertEquals("Restore previous state", summary(STARTUP, input(KioskConfig(kioskHours = hours.copy(enabled = false)))))
    }

    @Test fun `hardening summary counts switches that are on`() {
        val none = Hardening(blockSafeBoot = false, blockFactoryReset = false, keepScreenOn = false)
        assertEquals("0 of 11 on", summary(HARDENING, input(KioskConfig(hardening = none))))
        assertEquals("3 of 11 on", summary(HARDENING, input(KioskConfig(hardening = Hardening()))))
        val all = Hardening(true, true, true, true, true, true, true, true, true, true, true)
        assertEquals("11 of 11 on", summary(HARDENING, input(KioskConfig(hardening = all))))
    }

    @Test fun `transfer summary is static`() {
        assertEquals("Export or import settings", summary(TRANSFER))
    }

    @Test fun `updates summary and marker`() {
        assertEquals("Version 0.6.0", summary(UPDATES))
        assertEquals("Development build", summary(UPDATES, input(installed = null)))
        assertEquals("Update available: 0.7.0", summary(UPDATES, input(update = "0.7.0")))
        assertFalse(AdminCategories.marker(UPDATES, input()))
        assertTrue(AdminCategories.marker(UPDATES, input(update = "0.7.0")))
        AdminCategory.entries.filter { it != UPDATES }
            .forEach { assertFalse(it.name, AdminCategories.marker(it, input(update = "0.7.0"))) }
    }

    @Test fun `knox summary is the licence status`() {
        assertEquals("Licence active", summary(KNOX, input(knox = KnoxStatus.ACTIVE)))
        assertEquals("No licence", summary(KNOX, input(knox = KnoxStatus.NOT_ACTIVATED)))
        assertEquals("Activating…", summary(KNOX, input(knox = KnoxStatus.ACTIVATING)))
        assertEquals("Activation failed", summary(KNOX, input(knox = KnoxStatus.FAILED)))
    }

    @Test fun `about summary is the version`() {
        assertEquals("Version 0.6.0", summary(ABOUT))
        assertEquals("Development build", summary(ABOUT, input(installed = null)))
    }
}
