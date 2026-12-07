package com.bastion.kiosk.schedule

import java.time.ZonedDateTime

/** Whether kiosk should be on right now (data-model.md ScheduleDecider, FR-017). Pure. */
object ScheduleDecider {
    /**
     * The state the schedule wants: a valid hold's choice, otherwise the window. Null when kiosk
     * hours are off, meaning the schedule has no say.
     */
    fun desired(hours: KioskHours, hold: ScheduleHold?, now: ZonedDateTime): Boolean? {
        if (!hours.enabled) return null
        if (hold != null && holdValid(hold, now.toInstant().toEpochMilli())) return hold.active
        return ScheduleCalc.inWindow(hours, now)
    }

    /** A hold is void once `now >= until`. */
    fun holdValid(hold: ScheduleHold, now: Long): Boolean = now < hold.until
}
