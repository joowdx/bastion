package com.bastion.kiosk.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    private fun v(s: String) = AppVersion.parse(s)!!

    @Test fun parsesWithAndWithoutPrefix() {
        assertEquals(AppVersion(1, 2, 3), AppVersion.parse("1.2.3"))
        assertEquals(AppVersion(1, 2, 3), AppVersion.parse("v1.2.3"))
        assertEquals(AppVersion(0, 0, 0), AppVersion.parse("0.0.0"))
        assertEquals(AppVersion(999, 99, 99), AppVersion.parse("999.99.99"))
    }

    @Test fun rejectsInvalid() {
        listOf(
            "", " ", "1.2", "1.2.3.4", "01.2.3", "1.02.3", "1.2.03", "1.2.3-rc1", "1.2.3 ",
            "1000.0.0", "1.100.0", "1.0.100", "V1.2.3", "vv1.2.3", "a.b.c", "dev", "-1.0.0",
        ).forEach { assertNull(it, AppVersion.parse(it)) }
    }

    @Test fun ordersByMajorMinorPatch() {
        assertTrue(v("0.4.1") > v("0.4.0"))
        assertTrue(v("0.5.0") > v("0.4.99"))
        assertTrue(v("1.0.0") > v("0.99.99"))
        assertTrue(v("0.10.0") > v("0.9.0"))
        assertEquals(0, v("1.2.3").compareTo(v("v1.2.3")))
    }

    @Test fun versionCodeFormula() {
        assertEquals(400, v("0.4.0").versionCode)
        assertEquals(10203, v("1.2.3").versionCode)
        assertEquals(9_999_999, v("999.99.99").versionCode)
    }

    @Test fun versionCodeRisesWithVersion() {
        val sorted = listOf("0.0.1", "0.0.99", "0.1.0", "0.99.99", "1.0.0", "2.3.4").map(::v)
        assertEquals(sorted.map { it.versionCode }.sorted(), sorted.map { it.versionCode })
    }

    @Test fun displayText() {
        assertEquals("Bastion 0.4.0", AppVersion.displayText("0.4.0", official = true))
        assertEquals("Bastion (development build)", AppVersion.displayText("dev", official = false))
        assertEquals("Bastion (development build)", AppVersion.displayText("0.4.0", official = false))
    }

    @Test fun installedVersionOfDevelopmentBuildIsNull() {
        assertNull(AppVersion.installed(versionName = "dev", official = false))
        assertEquals(v("0.4.0"), AppVersion.installed(versionName = "0.4.0", official = true))
    }

    @Test fun toStringIsPlainVersion() {
        assertEquals("1.2.3", v("v1.2.3").toString())
    }
}
