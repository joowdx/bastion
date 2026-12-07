package com.bastion.kiosk.schedule

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Kiosk hours maths on the device's local wall clock (data-model.md ScheduleCalc, FR-012, FR-021).
 * Pure. Daylight saving follows `java.time`: a time in a spring gap moves forward by the gap, and
 * a repeated autumn time uses the earlier offset.
 */
object ScheduleCalc {
    /** The next scheduled switch: at [at], kiosk turns on if [toActive], otherwise off. */
    data class Change(val at: ZonedDateTime, val toActive: Boolean)

    /** One run of kiosk hours, which belongs to the day it starts on. */
    private data class Window(val start: ZonedDateTime, val end: ZonedDateTime)

    fun inWindow(hours: KioskHours, now: ZonedDateTime): Boolean = current(hours, now) != null

    /** Null when the schedule is off (or, defensively, invalid). */
    fun nextChange(hours: KioskHours, now: ZonedDateTime): Change? {
        if (!hours.enabled || !hours.isValid()) return null
        current(hours, now)?.let { return Change(it.end, toActive = false) }
        val today = now.toLocalDate()
        // A selected day always comes within 7 days; the 8th covers today's start already passed.
        return (0L..8L).asSequence()
            .mapNotNull { window(hours, today.plusDays(it), now) }
            .map { it.start }
            .firstOrNull { it.isAfter(now) }
            ?.let { Change(it, toActive = true) }
    }

    /** The window [now] is in: today's, or yesterday's when it crosses midnight. */
    private fun current(hours: KioskHours, now: ZonedDateTime): Window? {
        if (!hours.enabled || !hours.isValid()) return null
        val today = now.toLocalDate()
        return listOf(today.minusDays(1), today)
            .mapNotNull { window(hours, it, now) }
            .firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
    }

    /** The window starting on [day], or null if [day] isn't selected or DST left it empty. */
    private fun window(hours: KioskHours, day: LocalDate, zoneOf: ZonedDateTime): Window? {
        if (day.dayOfWeek !in hours.days) return null
        val zone = zoneOf.zone
        val start = ZonedDateTime.of(day, time(hours.start), zone)
        val endDay = if (hours.end > hours.start) day else day.plusDays(1)
        val end = ZonedDateTime.of(endDay, time(hours.end), zone)
        return if (end.isAfter(start)) Window(start, end) else null
    }

    private fun time(minutes: Int): LocalTime = LocalTime.of(minutes / 60, minutes % 60)
}
