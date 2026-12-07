package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.schedule.KioskHours
import com.bastion.kiosk.schedule.ScheduleCalc
import com.bastion.kiosk.schedule.ScheduleDecider
import com.bastion.kiosk.schedule.ScheduleState
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What the kiosk hours rows and the status card read (009 contracts/admin-ui.md). */
data class HoursUi(
    val state: ScheduleState = ScheduleState(),
    /** False on API 31–32 when Alarms & reminders is off (research R5). */
    val exactAlarms: Boolean = true,
)

/** The kiosk hours lines on the admin home's status card (FR-019, FR-020). */
data class HoursStatus(val next: String?, val skipped: String?)

/** Plain words for kiosk hours. Pure; unit-tested in HoursTextTest. */
object HoursText {
    /** "08:00", or "8:00 AM" when the device uses the 12-hour clock. */
    fun time(minutes: Int, is24Hour: Boolean = true): String {
        val h = minutes / 60
        val m = minutes % 60
        if (is24Hour) return "%02d:%02d".format(Locale.ROOT, h, m)
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d %s".format(Locale.ROOT, h12, m, if (h < 12) "AM" else "PM")
    }

    fun dayShort(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

    fun dayFull(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    /** "Daily", "Mon–Fri", "Weekends", or runs such as "Mon, Wed–Fri", Monday first. */
    fun days(days: Set<DayOfWeek>): String {
        if (days.size == 7) return "Daily"
        if (days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)) return "Weekends"
        val runs = mutableListOf<MutableList<DayOfWeek>>()
        DayOfWeek.entries.filter { it in days }.forEach { d ->
            val last = runs.lastOrNull()
            if (last != null && last.last().value + 1 == d.value) last += d else runs += mutableListOf(d)
        }
        return runs.flatMap { run ->
            if (run.size >= 3) listOf("${dayShort(run.first())}–${dayShort(run.last())}") else run.map(::dayShort)
        }.joinToString(", ")
    }

    /** "08:00–18:00", with " (next day)" when the window crosses midnight (FR-012). */
    fun window(hours: KioskHours, is24Hour: Boolean = true): String =
        "${time(hours.start, is24Hour)}–${time(hours.end, is24Hour)}" + if (hours.end < hours.start) " (next day)" else ""

    /** The Kiosk hours switch's value: "Off" or "Mon–Fri, 08:00–18:00". */
    fun summary(hours: KioskHours, is24Hour: Boolean = true): String =
        if (!hours.enabled) "Off" else "${days(hours.days)}, ${window(hours, is24Hour)}"

    /**
     * The status card's lines while kiosk hours are on: the next change, or the hold, and a
     * skipped scheduled start until the next start (contracts/admin-ui.md "Admin home").
     */
    fun status(
        hours: KioskHours,
        state: ScheduleState,
        now: ZonedDateTime,
        is24Hour: Boolean = true,
    ): HoursStatus {
        if (!hours.enabled) return HoursStatus(null, null)
        val nowMillis = now.toInstant().toEpochMilli()
        val hold = state.hold?.takeIf { ScheduleDecider.holdValid(it, nowMillis) }
        val next = if (hold != null) {
            val after = ScheduleCalc.nextChange(hours, Instant.ofEpochMilli(hold.until).atZone(now.zone))
            val then = after?.let { " · ${if (it.toActive) "starts again" else "stops"} ${whenText(it.at, now, is24Hour)}" }.orEmpty()
            (if (hold.active) "Started by hand" else "Stopped by hand") + then
        } else {
            ScheduleCalc.nextChange(hours, now)?.let {
                "Next: ${if (it.toActive) "starts" else "stops"} ${whenText(it.at, now, is24Hour)}"
            }
        }
        val skipped = state.skipped?.let { s ->
            val at = Instant.ofEpochMilli(s.at).atZone(now.zone)
            val time = time(at.hour * 60 + at.minute, is24Hour)
            "Scheduled start at $time skipped" + (s.problems.firstOrNull()?.let { ": ${it.message()}" } ?: "")
        }
        return HoursStatus(next, skipped)
    }

    /** "today at 18:00", "tomorrow at 08:00" or "Mon at 08:00". */
    private fun whenText(at: ZonedDateTime, now: ZonedDateTime, is24Hour: Boolean): String {
        val day = when (ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())) {
            0L -> "today"
            1L -> "tomorrow"
            else -> dayShort(at.dayOfWeek)
        }
        return "$day at ${time(at.hour * 60 + at.minute, is24Hour)}"
    }
}
