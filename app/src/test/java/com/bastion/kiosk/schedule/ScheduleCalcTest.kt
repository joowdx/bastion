package com.bastion.kiosk.schedule

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** data-model.md ScheduleCalc (FR-012, FR-021). */
class ScheduleCalcTest {
    private val utc = ZoneId.of("UTC")
    private val berlin = ZoneId.of("Europe/Berlin")

    /** 2026-12-07 is a Monday. */
    private fun at(day: Int, hour: Int, minute: Int = 0, zone: ZoneId = utc) =
        ZonedDateTime.of(LocalDateTime.of(2026, 12, day, hour, minute), zone)

    private val weekdays = KioskHours(enabled = true) // Mon–Fri 08:00–18:00

    @Test fun `same-day window inside before and after`() {
        assertTrue(ScheduleCalc.inWindow(weekdays, at(7, 8)))
        assertTrue(ScheduleCalc.inWindow(weekdays, at(7, 17, 59)))
        assertFalse(ScheduleCalc.inWindow(weekdays, at(7, 7, 59)))
        assertFalse(ScheduleCalc.inWindow(weekdays, at(7, 18)))

        assertEquals(ScheduleCalc.Change(at(7, 18), toActive = false), ScheduleCalc.nextChange(weekdays, at(7, 12)))
        assertEquals(ScheduleCalc.Change(at(7, 8), toActive = true), ScheduleCalc.nextChange(weekdays, at(7, 6)))
        assertEquals(ScheduleCalc.Change(at(8, 8), toActive = true), ScheduleCalc.nextChange(weekdays, at(7, 18)))
    }

    @Test fun `overnight window belongs to its start day`() {
        val friNight = KioskHours(enabled = true, start = 22 * 60, end = 6 * 60, days = setOf(FRIDAY))
        // Friday 2026-12-11 22:00 to Saturday 06:00.
        assertTrue(ScheduleCalc.inWindow(friNight, at(11, 22)))
        assertTrue(ScheduleCalc.inWindow(friNight, at(12, 5, 59)))
        assertFalse(ScheduleCalc.inWindow(friNight, at(12, 6)))
        assertFalse(ScheduleCalc.inWindow(friNight, at(13, 5, 59)))
        assertFalse(ScheduleCalc.inWindow(friNight, at(11, 5, 59)))

        assertEquals(ScheduleCalc.Change(at(12, 6), false), ScheduleCalc.nextChange(friNight, at(11, 23)))
        assertEquals(ScheduleCalc.Change(at(11, 22), true), ScheduleCalc.nextChange(friNight, at(11, 21)))
        assertEquals(ScheduleCalc.Change(at(18, 22), true), ScheduleCalc.nextChange(friNight, at(12, 7)))
    }

    @Test fun `unselected days never run`() {
        val wed = KioskHours(enabled = true, days = setOf(WEDNESDAY))
        assertFalse(ScheduleCalc.inWindow(wed, at(7, 12))) // Monday
        assertTrue(ScheduleCalc.inWindow(wed, at(9, 12))) // Wednesday
        assertEquals(ScheduleCalc.Change(at(9, 8), true), ScheduleCalc.nextChange(wed, at(7, 12)))
    }

    @Test fun `week wraps to the next selected day`() {
        val mon = KioskHours(enabled = true, days = setOf(MONDAY))
        // Monday after the window: next start is the following Monday.
        assertEquals(ScheduleCalc.Change(at(14, 8), true), ScheduleCalc.nextChange(mon, at(7, 19)))
        // Sunday night before.
        val sunday = ZonedDateTime.of(LocalDateTime.of(2026, 12, 13, 23, 0), utc)
        assertEquals(ScheduleCalc.Change(at(14, 8), true), ScheduleCalc.nextChange(mon, sunday))
    }

    @Test fun `spring gap moves the start forward`() {
        // Europe/Berlin, Sunday 2026-03-29: 02:00 jumps to 03:00.
        val hours = KioskHours(enabled = true, start = 2 * 60 + 30, end = 18 * 60, days = setOf(SUNDAY))
        val before = ZonedDateTime.of(LocalDateTime.of(2026, 3, 29, 1, 0), berlin)
        val change = ScheduleCalc.nextChange(hours, before)!!
        assertTrue(change.toActive)
        assertEquals(LocalDateTime.of(2026, 3, 29, 3, 30), change.at.toLocalDateTime())
        assertEquals(ZoneOffset.ofHours(2), change.at.offset)
        assertTrue(ScheduleCalc.inWindow(hours, change.at))
    }

    @Test fun `autumn overlap uses the earlier offset`() {
        // Europe/Berlin, Sunday 2026-10-25: 03:00 falls back to 02:00.
        val hours = KioskHours(enabled = true, start = 2 * 60 + 30, end = 18 * 60, days = setOf(SUNDAY))
        val before = ZonedDateTime.of(LocalDateTime.of(2026, 10, 25, 1, 0), berlin)
        val change = ScheduleCalc.nextChange(hours, before)!!
        assertEquals(LocalDateTime.of(2026, 10, 25, 2, 30), change.at.toLocalDateTime())
        assertEquals(ZoneOffset.ofHours(2), change.at.offset)
    }

    @Test fun `schedule off gives null and never in window`() {
        val off = KioskHours(enabled = false)
        assertNull(ScheduleCalc.nextChange(off, at(7, 12)))
        assertFalse(ScheduleCalc.inWindow(off, at(7, 12)))
    }

    @Test fun `next change is always in the future`() {
        val daily = KioskHours(enabled = true, start = 22 * 60, end = 6 * 60, days = java.time.DayOfWeek.entries.toSet())
        var now = at(7, 0)
        repeat(200) {
            val c = ScheduleCalc.nextChange(daily, now)!!
            assertTrue(c.at.isAfter(now))
            assertEquals(!ScheduleCalc.inWindow(daily, now), c.toActive)
            now = now.plusMinutes(53)
        }
    }
}
