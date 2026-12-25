package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.schedule.KioskHours
import java.time.DayOfWeek

/*
 * Edits to the stored kiosk hours. Pure; unit-tested in HoursEditTest. The screen checks what it
 * shows first; an edit that would still leave the stored hours invalid does nothing (009 FR-013).
 */

fun KioskHours.withStart(minutes: Int): KioskHours = ifValid(copy(start = minutes))

fun KioskHours.withEnd(minutes: Int): KioskHours = ifValid(copy(end = minutes))

fun KioskHours.withDay(day: DayOfWeek, on: Boolean): KioskHours =
    ifValid(copy(days = if (on) days + day else days - day))

private fun KioskHours.ifValid(changed: KioskHours) = if (changed.isValid()) changed else this
