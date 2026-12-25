package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The app list on the Kiosk page and the admin home. */
class AppsTextTest {
    private val label = { p: String -> mapOf("com.shop.menu" to "Menu", "com.shop.pay" to "Payments")[p] ?: p }
    private val two = KioskConfig(mode = KioskMode.MULTI_APP, allowedPackages = listOf("com.shop.menu", "com.shop.pay"))

    @Test fun `the summary names the apps and marks the missing ones`() {
        assertEquals("Menu, Payments", AppsText.summary(two, emptyList(), label))
        assertEquals("Menu, Payments (not installed)", AppsText.summary(two, listOf("com.shop.pay"), label))
    }

    @Test fun `the summary says when nothing is chosen`() {
        assertEquals("No apps chosen", AppsText.summary(two.copy(allowedPackages = emptyList()), emptyList(), label))
        assertEquals("No app chosen", AppsText.summary(KioskConfig(), emptyList(), label))
    }

    @Test fun `the home warns about missing apps`() {
        assertNull(AppsText.missingWarning(emptyList(), label))
        assertEquals("Payments isn't installed", AppsText.missingWarning(listOf("com.shop.pay"), label))
        assertEquals("2 kiosk apps aren't installed", AppsText.missingWarning(two.allowedPackages, label))
    }

    @Test fun `going to a single app keeps the first and asks only when apps would be lost`() {
        assertEquals("com.shop.menu", two.keptAppIfOthersLost())
        assertNull(two.copy(allowedPackages = listOf("com.shop.menu")).keptAppIfOthersLost())
        assertNull(two.copy(allowedPackages = emptyList()).keptAppIfOthersLost())
        assertEquals(two.copy(mode = KioskMode.SINGLE_APP, allowedPackages = listOf("com.shop.menu")), two.toSingleApp())
    }
}
