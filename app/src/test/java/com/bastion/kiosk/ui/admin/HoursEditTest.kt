package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.schedule.KioskHours
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import org.junit.Assert.assertEquals
import org.junit.Test

/** 009 FR-013: edits made on top of the stored hours, whatever the screen was showing. */
class HoursEditTest {
    private val hours = KioskHours(enabled = true, start = 480, end = 1080, days = setOf(MONDAY, FRIDAY))

    @Test fun `each edit changes only its own field`() {
        assertEquals(hours.copy(start = 540), hours.withStart(540))
        assertEquals(hours.copy(end = 1200), hours.withEnd(1200))
        assertEquals(hours.copy(days = setOf(MONDAY, FRIDAY, SATURDAY)), hours.withDay(SATURDAY, on = true))
        assertEquals(hours.copy(days = setOf(FRIDAY)), hours.withDay(MONDAY, on = false))
    }

    @Test fun `quick edits from the same screen state all survive`() {
        val edits = listOf<(KioskHours) -> KioskHours>(
            { it.withDay(SATURDAY, on = true) }, { it.withStart(540) }, { it.copy(enabled = false) },
        )
        assertEquals(
            KioskHours(enabled = false, start = 540, end = 1080, days = setOf(MONDAY, FRIDAY, SATURDAY)),
            edits.fold(hours) { h, edit -> edit(h) },
        )
    }

    @Test fun `an edit that would make the stored hours invalid does nothing`() {
        assertEquals(hours, hours.withStart(1080))
        assertEquals(hours, hours.withEnd(480))
        // Two quick taps on the last two days: the second one would leave none.
        assertEquals(setOf(FRIDAY), hours.withDay(MONDAY, on = false).withDay(FRIDAY, on = false).days)
    }
}
