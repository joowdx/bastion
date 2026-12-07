package com.bastion.kiosk.schedule

import java.time.DayOfWeek

/**
 * When kiosk runs by itself (data-model.md KioskHours). [start] and [end] are minutes after local
 * midnight; `end < start` means the window ends on the next day (FR-012). Pure data.
 */
data class KioskHours(
    val enabled: Boolean = false,
    val start: Int = 8 * 60,
    val end: Int = 18 * 60,
    val days: Set<DayOfWeek> = WEEKDAYS,
) {
    /** FR-013, checked whether or not [enabled] is set, so a stored schedule is always valid. */
    fun isValid(): Boolean = start in MINUTES && end in MINUTES && start != end && days.isNotEmpty()

    companion object {
        val MINUTES = 0 until 24 * 60
        val WEEKDAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
    }
}
