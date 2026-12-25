package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.config.KnoxOptions
import com.bastion.kiosk.schedule.KioskHours
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 002 FR-009: the import preview names everything the file will change. */
class ImportTextTest {
    private val label = { p: String -> mapOf("com.shop.menu" to "Menu", "com.shop.pay" to "Payments")[p] ?: p }
    private val single = KioskConfig(mode = KioskMode.SINGLE_APP, allowedPackages = listOf("com.shop.menu"))
    private val multi = KioskConfig(mode = KioskMode.MULTI_APP, allowedPackages = listOf("com.shop.menu", "com.shop.pay"))

    private fun preview(c: KioskConfig, missing: List<String> = emptyList(), pin: Boolean = false, startable: Boolean = true) =
        ImportPreview(c, missing, replacesPin = pin, startable = startable)

    private fun lines(c: KioskConfig, knox: Boolean = true, active: Boolean = false, is24Hour: Boolean = true) =
        ImportText.lines(c, knox, active, is24Hour, label)

    /** One instance per property of [type], each with only that one true. A new flag joins by itself. */
    private fun <T : Any> eachFlagAlone(type: Class<T>): List<T> {
        val flags = type.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }
        assertTrue("only on/off options expected in ${type.simpleName}", flags.all { it.type == Boolean::class.java })
        val constructor = type.getDeclaredConstructor(*Array(flags.size) { Boolean::class.java })
        return flags.indices.map { on -> constructor.newInstance(*Array<Any>(flags.size) { it == on }) }
    }

    @Test fun `every hardening switch has its own label`() {
        val labels = eachFlagAlone(Hardening::class.java).map { ImportText.hardeningOn(it) }
        labels.forEach { assertEquals(1, it.size) }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test fun `every Knox option has its own label`() {
        val labels = eachFlagAlone(KnoxOptions::class.java).map { ImportText.knoxOn(it) }
        labels.forEach { assertEquals(1, it.size) }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test fun `app control switches are listed`() {
        val h = Hardening(false, false, false, quietOtherApps = true, noAnimations = true)
        assertTrue("Hardening on: quiet other apps, turn off animations" in lines(single.copy(hardening = h)))
    }

    @Test fun `nothing on reads as none`() {
        val c = KioskConfig(hardening = Hardening(false, false, false), knox = KnoxOptions(false, false, false, false))
        assertTrue("Apps: none" in lines(c))
        assertTrue("Hardening on: none" in lines(c))
        assertTrue("Knox options on: none" in lines(c))
        assertFalse(lines(c, knox = false).any { it.startsWith("Knox") })
    }

    @Test fun `kiosk hours decide after a reboot when the file turns them on`() {
        val always = single.copy(bootBehavior = BootBehavior.ALWAYS_KIOSK)
        assertTrue("After a reboot: always start kiosk" in lines(always))
        val hours = always.copy(kioskHours = KioskHours(enabled = true))
        assertTrue("After a reboot: kiosk hours decide (always start kiosk when they are off)" in lines(hours))
    }

    @Test fun `apps are shown by name`() {
        assertTrue("Apps: Menu, Payments" in lines(multi))
    }

    @Test fun `kiosk hours show their times and that kiosk stays as it is`() {
        val c = single.copy(kioskHours = KioskHours(enabled = true))
        val off = lines(c)
        val at = off.indexOf("Kiosk hours: Mon–Fri, 08:00–18:00")
        assertTrue(at >= 0)
        assertEquals("Kiosk stays off until the next kiosk hours change.", off[at + 1])
        assertTrue("Kiosk stays on until the next kiosk hours change." in lines(c, active = true))
        assertTrue("Kiosk hours: Mon–Fri, 8:00 AM–6:00 PM" in lines(c, is24Hour = false))
    }

    @Test fun `kiosk hours off say only that`() {
        assertTrue("Kiosk hours: off" in lines(single))
        assertFalse(lines(single).any { "until the next" in it })
    }

    @Test fun `no warnings for a file that fits this device`() {
        assertEquals(emptyList<String>(), ImportText.warnings(preview(single), label))
    }

    @Test fun `a missing single app blocks kiosk`() {
        assertEquals(
            listOf("Not installed on this device: Menu. Kiosk shows only Bastion's locked screen until it is installed."),
            ImportText.warnings(preview(single, listOf("com.shop.menu")), label),
        )
    }

    @Test fun `missing apps in multi-app mode are only left out`() {
        assertEquals(
            listOf("Not installed on this device: Payments. It won't show in kiosk until it is installed."),
            ImportText.warnings(preview(multi, listOf("com.shop.pay")), label),
        )
        assertEquals(
            listOf("Not installed on this device: Menu, Payments. They won't show in kiosk until they are installed."),
            ImportText.warnings(preview(multi, multi.allowedPackages), label),
        )
    }

    @Test fun `the PIN and a bad app choice are called out`() {
        assertEquals(
            listOf(
                "The admin PIN will be replaced by the PIN from this file.",
                "Kiosk mode cannot start until the app choice is fixed.",
            ),
            ImportText.warnings(preview(single.copy(allowedPackages = emptyList()), pin = true, startable = false), label),
        )
    }
}
