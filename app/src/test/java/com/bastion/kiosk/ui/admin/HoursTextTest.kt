package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.schedule.KioskHours
import com.bastion.kiosk.schedule.ScheduleHold
import com.bastion.kiosk.schedule.ScheduleState
import com.bastion.kiosk.schedule.SkippedStart
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** 009 contracts/admin-ui.md "Startup › Kiosk hours" and "Admin home" (FR-019, FR-020). */
class HoursTextTest {
    private val zone = ZoneId.of("UTC")
    private val weekdays = KioskHours(enabled = true)

    /** 2026-12-07 is a Monday. */
    private fun at(day: Int, hour: Int, min: Int = 0) = ZonedDateTime.of(LocalDateTime.of(2026, 12, day, hour, min), zone)
    private fun millis(day: Int, hour: Int) = at(day, hour).toInstant().toEpochMilli()

    @Test fun `times follow the device clock format`() {
        assertEquals("08:00", HoursText.time(480))
        assertEquals("22:05", HoursText.time(22 * 60 + 5))
        assertEquals("8:00 AM", HoursText.time(480, is24Hour = false))
        assertEquals("12:00 AM", HoursText.time(0, is24Hour = false))
        assertEquals("12:30 PM", HoursText.time(12 * 60 + 30, is24Hour = false))
        assertEquals("6:00 PM", HoursText.time(18 * 60, is24Hour = false))
    }

    @Test fun `days read as ranges`() {
        assertEquals("Mon–Fri", HoursText.days(KioskHours.WEEKDAYS))
        assertEquals("Daily", HoursText.days(DayOfWeek.entries.toSet()))
        assertEquals("Weekends", HoursText.days(setOf(SATURDAY, SUNDAY)))
        assertEquals("Mon, Wed, Fri", HoursText.days(setOf(MONDAY, WEDNESDAY, FRIDAY)))
        assertEquals("Wed–Sat", HoursText.days(setOf(WEDNESDAY, DayOfWeek.THURSDAY, FRIDAY, SATURDAY)))
        assertEquals("Mon, Sun", HoursText.days(setOf(MONDAY, SUNDAY)))
    }

    @Test fun `switch summary is the value only`() {
        assertEquals("Off", HoursText.summary(KioskHours()))
        assertEquals("Mon–Fri, 08:00–18:00", HoursText.summary(weekdays))
        assertEquals(
            "Daily, 22:00–06:00 (next day)",
            HoursText.summary(KioskHours(true, 22 * 60, 6 * 60, DayOfWeek.entries.toSet())),
        )
    }

    @Test fun `status shows the next change`() {
        assertEquals(HoursStatus("Next: stops today at 18:00", null), HoursText.status(weekdays, ScheduleState(), at(7, 10)))
        assertEquals(HoursStatus("Next: starts tomorrow at 08:00", null), HoursText.status(weekdays, ScheduleState(), at(7, 19)))
        // Friday evening: next start is Monday.
        assertEquals(HoursStatus("Next: starts Mon at 08:00", null), HoursText.status(weekdays, ScheduleState(), at(11, 19)))
    }

    @Test fun `status shows a hold`() {
        val stopped = ScheduleState(hold = ScheduleHold(active = false, until = millis(11, 18)))
        assertEquals("Stopped by hand · starts again Mon at 08:00", HoursText.status(weekdays, stopped, at(11, 10)).next)
        val started = ScheduleState(hold = ScheduleHold(active = true, until = millis(8, 8)))
        assertEquals("Started by hand · stops tomorrow at 18:00", HoursText.status(weekdays, started, at(7, 20)).next)
        // An expired hold reads as the plain schedule.
        val old = ScheduleState(hold = ScheduleHold(active = false, until = millis(7, 9)))
        assertEquals("Next: stops today at 18:00", HoursText.status(weekdays, old, at(7, 10)).next)
    }

    @Test fun `status shows a skipped start`() {
        val skipped = ScheduleState(skipped = SkippedStart(millis(7, 8), listOf(StartProblem.NO_PIN, StartProblem.NO_APPS)))
        assertEquals(
            "Scheduled start at 08:00 skipped: ${StartProblem.NO_PIN.message()}",
            HoursText.status(weekdays, skipped, at(7, 9)).skipped,
        )
        val none = ScheduleState(skipped = SkippedStart(millis(7, 8), emptyList()))
        assertEquals("Scheduled start at 08:00 skipped", HoursText.status(weekdays, none, at(7, 9)).skipped)
    }

    @Test fun `status is empty while hours are off`() {
        assertEquals(HoursStatus(null, null), HoursText.status(KioskHours(), ScheduleState(), at(7, 10)))
    }
}
