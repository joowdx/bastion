package com.bastion.kiosk.schedule

import com.bastion.kiosk.policy.StartProblem

/**
 * Kiosk hours bookkeeping (data-model.md ScheduleState). Stored in `KioskConfigStore`, never
 * exported (FR-022).
 */
data class ScheduleState(
    val hold: ScheduleHold? = null,
    val skipped: SkippedStart? = null,
)

/** A manual start or stop against the schedule, void once `now >= until` (FR-017). */
data class ScheduleHold(val active: Boolean, val until: Long)

/** The last scheduled start that couldn't happen, and why (FR-019). */
data class SkippedStart(val at: Long, val problems: List<StartProblem>)
