package com.bastion.kiosk.schedule

import java.time.Instant
import java.time.ZonedDateTime

/** Whether kiosk should be on right now, and what still applies (data-model.md ScheduleDecider, FR-017). Pure. */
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

    /**
     * [hold] under the [hours] as they are now: dropped once it is over, otherwise ending at their
     * next change, so editing the hours moves its end with them.
     */
    fun currentHold(hours: KioskHours, hold: ScheduleHold?, now: ZonedDateTime): ScheduleHold? {
        if (hold == null || !holdValid(hold, now.toInstant().toEpochMilli())) return null
        return holdUntilNextChange(hours, hold.active, now)
    }

    /** The hold that keeps kiosk [active] against the schedule, or null when they agree. */
    fun holdFor(hours: KioskHours, active: Boolean, now: ZonedDateTime): ScheduleHold? =
        if (!hours.enabled || active == ScheduleCalc.inWindow(hours, now)) null
        else holdUntilNextChange(hours, active, now)

    private fun holdUntilNextChange(hours: KioskHours, active: Boolean, now: ZonedDateTime): ScheduleHold? =
        ScheduleCalc.nextChange(hours, now)?.let { ScheduleHold(active, it.at.toInstant().toEpochMilli()) }

    /** Whether [skipped] is the start of the window [now] is in, already tried and reported (FR-019). */
    fun alreadySkipped(hours: KioskHours, skipped: SkippedStart?, now: ZonedDateTime): Boolean {
        if (skipped == null) return false
        val at = Instant.ofEpochMilli(skipped.at).atZone(now.zone)
        return ScheduleCalc.inWindow(hours, at) &&
            ScheduleCalc.nextChange(hours, at) == ScheduleCalc.nextChange(hours, now)
    }
}
