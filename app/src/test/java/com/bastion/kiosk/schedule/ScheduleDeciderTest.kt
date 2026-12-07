package com.bastion.kiosk.schedule

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** data-model.md ScheduleDecider, ScheduleHold.active and ScheduleHold.until (FR-017). */
class ScheduleDeciderTest {
    private val zone = ZoneId.of("UTC")
    private val hours = KioskHours(enabled = true) // Mon–Fri 08:00–18:00

    /** Monday 2026-12-07. */
    private fun at(hour: Int) = ZonedDateTime.of(LocalDateTime.of(2026, 12, 7, hour, 0), zone)
    private fun millis(hour: Int) = at(hour).toInstant().toEpochMilli()

    @Test fun `no hold follows the window`() {
        assertEquals(true, ScheduleDecider.desired(hours, null, at(9)))
        assertEquals(false, ScheduleDecider.desired(hours, null, at(19)))
    }

    @Test fun `a valid hold wins`() {
        val stopped = ScheduleHold(active = false, until = millis(18))
        assertEquals(false, ScheduleDecider.desired(hours, stopped, at(10)))
        val started = ScheduleHold(active = true, until = millis(8) + 24 * 3_600_000L)
        assertEquals(true, ScheduleDecider.desired(hours, started, at(19)))
    }

    @Test fun `an expired hold is ignored`() {
        val stopped = ScheduleHold(active = false, until = millis(10))
        assertEquals(true, ScheduleDecider.desired(hours, stopped, at(10)))
        assertEquals(true, ScheduleDecider.desired(hours, stopped, at(11)))
        assertEquals(false, ScheduleDecider.holdValid(stopped, millis(10)))
        assertEquals(true, ScheduleDecider.holdValid(stopped, millis(10) - 1))
    }

    @Test fun `hours off gives null`() {
        val off = hours.copy(enabled = false)
        assertNull(ScheduleDecider.desired(off, null, at(9)))
        assertNull(ScheduleDecider.desired(off, ScheduleHold(true, millis(18)), at(9)))
    }
}
