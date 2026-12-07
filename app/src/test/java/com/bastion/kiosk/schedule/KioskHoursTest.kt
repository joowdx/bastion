package com.bastion.kiosk.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

class KioskHoursTest {
    @Test fun `defaults are off, 08_00 to 18_00, Monday to Friday`() {
        val h = KioskHours()
        assertFalse(h.enabled)
        assertEquals(8 * 60, h.start)
        assertEquals(18 * 60, h.end)
        assertEquals(setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), h.days)
        assertTrue(h.isValid())
    }

    @Test fun `an empty day set is invalid`() {
        assertFalse(KioskHours(days = emptySet()).isValid())
    }

    @Test fun `start equal to end is invalid`() {
        assertFalse(KioskHours(start = 600, end = 600).isValid())
        assertFalse(KioskHours(start = 0, end = 0).isValid())
    }

    @Test fun `times outside 0 to 1439 are invalid`() {
        listOf(-1, 1440, 2000).forEach { t ->
            assertFalse("start $t", KioskHours(start = t).isValid())
            assertFalse("end $t", KioskHours(end = t).isValid())
        }
        assertTrue(KioskHours(start = 0, end = 1439).isValid())
    }

    @Test fun `an overnight window is valid`() {
        assertTrue(KioskHours(start = 22 * 60, end = 6 * 60).isValid())
        assertTrue(KioskHours(start = 1439, end = 0, days = setOf(FRIDAY)).isValid())
    }

    @Test fun `an off schedule is checked by the same rules`() {
        assertTrue(KioskHours(enabled = false).isValid())
        assertTrue(KioskHours(enabled = true).isValid())
        assertFalse(KioskHours(enabled = false, days = emptySet()).isValid())
        assertFalse(KioskHours(enabled = false, start = 300, end = 300).isValid())
        assertFalse(KioskHours(enabled = false, end = 1440).isValid())
    }

    @Test fun `every single day is a valid day set`() {
        DayOfWeek.entries.forEach { assertTrue(it.name, KioskHours(days = setOf(it)).isValid()) }
        assertTrue(KioskHours(days = setOf(SATURDAY, SUNDAY)).isValid())
    }
}
