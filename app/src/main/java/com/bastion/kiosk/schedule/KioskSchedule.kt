package com.bastion.kiosk.schedule

import com.bastion.kiosk.boot.BootAction
import com.bastion.kiosk.boot.BootDecider
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.exit.ExitNotifier
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.policy.SwitchSource
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the schedule needs from kiosk start and stop; KioskController behind a seam for tests. */
interface KioskSwitcher {
    suspend fun isActive(): Boolean
    suspend fun isDeviceOwner(): Boolean
    suspend fun startProblems(): List<StartProblem>

    /** As `KioskController.start`: the problems, empty when on, or null when another switch runs. */
    suspend fun start(source: SwitchSource): List<StartProblem>?
    suspend fun stop(source: SwitchSource)
}

/** The stored config and ScheduleState; KioskConfigStore behind a seam for tests. */
interface ScheduleStore {
    suspend fun config(): KioskConfig
    suspend fun scheduleState(): ScheduleState
    suspend fun setHold(hold: ScheduleHold?)
    suspend fun setSkipped(skipped: SkippedStart?)
}

/**
 * Kiosk hours (009 US3, research R7, R8): one [reconcile] entry point puts kiosk in the state the
 * schedule wants and sets the next alarms. Every run happens under one mutex, off the main thread,
 * and recomputes from the clock, so a late or duplicate alarm is harmless.
 */
class KioskSchedule(
    private val store: ScheduleStore,
    private val switcher: KioskSwitcher,
    private val alarms: AlarmScheduler,
    private val notifier: ExitNotifier,
    private val io: CoroutineDispatcher,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    /**
     * Starts or stops kiosk to match the schedule, then sets the alarms. With [afterBoot] the
     * schedule makes the boot decision (FR-018) and the decided action is returned; a reboot
     * cleared the alarms, so they are set again.
     */
    suspend fun reconcile(now: Long = clock(), afterBoot: Boolean = false): BootAction? = run {
        reconcileLocked(now, afterBoot)
    }

    /**
     * After a manual start or stop has run (research R8): writes a hold when it goes against the
     * schedule and clears it otherwise, clears a skipped start on a start, then reschedules.
     */
    suspend fun recordManual(active: Boolean, now: Long = clock()) = run {
        val hours = store.config().kioskHours
        val state = store.scheduleState()
        if (active && state.skipped != null) store.setSkipped(null)
        val at = at(now)
        val hold = if (hours.enabled && active != ScheduleCalc.inWindow(hours, at)) {
            ScheduleCalc.nextChange(hours, at)?.let { ScheduleHold(active, it.at.toInstant().toEpochMilli()) }
        } else null
        if (hold != state.hold) store.setHold(hold)
        reconcileLocked(now, afterBoot = false)
    }

    /** The WARNING alarm: "Kiosk starts in 1 minute", only while kiosk is off (FR-016). */
    suspend fun onWarning(now: Long = clock()) = run {
        val start = upcomingStart(store.config().kioskHours, store.scheduleState().hold, at(now))
        if (start != null && !switcher.isActive() && start - now <= WARNING_REACH) {
            notifier.showWarning(start)
        }
    }

    private suspend fun <T> run(block: suspend () -> T): T =
        withContext(NonCancellable + io) { mutex.withLock { block() } }

    private suspend fun reconcileLocked(now: Long, afterBoot: Boolean): BootAction? {
        val config = store.config()
        val hours = config.kioskHours
        var state = store.scheduleState()
        if (!hours.enabled) {
            if (state.hold != null) store.setHold(null)
            if (state.skipped != null) store.setSkipped(null)
            AlarmKind.entries.forEach(alarms::cancel)
            notifier.hideWarning()
            return null
        }
        val at = at(now)
        state.hold?.takeIf { !ScheduleDecider.holdValid(it, now) }?.let {
            store.setHold(null)
            state = state.copy(hold = null)
        }
        val desired = ScheduleDecider.desired(hours, state.hold, at) ?: return null

        var retry = false
        var action: BootAction? = null
        if (afterBoot) {
            val problems = switcher.startProblems()
            action = BootDecider.decide(
                bootBehavior = config.bootBehavior,
                lastActive = switcher.isActive(),
                isDeviceOwner = switcher.isDeviceOwner(),
                startable = problems.isEmpty(),
                scheduled = desired,
            )
            if (action == BootAction.START_KIOSK) {
                retry = start(SwitchSource.BOOT, now)
            } else {
                if (desired) skip(problems, now)
                switcher.stop(SwitchSource.BOOT)
            }
        } else {
            val active = switcher.isActive()
            if (desired && !active) retry = start(SwitchSource.SCHEDULE, now)
            if (!desired && active) {
                switcher.stop(SwitchSource.SCHEDULE)
                retry = switcher.isActive() // still on: another switch was running
            }
        }

        if (retry) alarms.set(AlarmKind.RETRY, now + RETRY_DELAY) else alarms.cancel(AlarmKind.RETRY)

        val change = ScheduleCalc.nextChange(hours, at)
        if (change == null) {
            alarms.cancel(AlarmKind.CHANGE)
        } else {
            val changeAt = change.at.toInstant().toEpochMilli()
            // A hold from an older schedule may end before the next change; wake up for it too.
            alarms.set(AlarmKind.CHANGE, state.hold?.until?.let { minOf(it, changeAt) } ?: changeAt)
        }
        val start = upcomingStart(hours, state.hold, at)
        if (start != null && !switcher.isActive()) {
            alarms.set(AlarmKind.WARNING, start - WARNING_LEAD)
        } else {
            alarms.cancel(AlarmKind.WARNING)
            notifier.hideWarning()
        }
        return action
    }

    /** Starts kiosk; true when another switch was running and it must be retried. */
    private suspend fun start(source: SwitchSource, now: Long): Boolean {
        val problems = switcher.start(source) ?: return true
        if (problems.isEmpty()) {
            if (store.scheduleState().skipped != null) store.setSkipped(null)
            notifier.hideWarning()
        } else {
            skip(problems, now)
        }
        return false
    }

    /** A scheduled start that can't happen: kiosk stays off and the admin home says why (FR-019). */
    private suspend fun skip(problems: List<StartProblem>, now: Long) {
        store.setSkipped(SkippedStart(now, problems))
        notifier.hideWarning()
    }

    /** The next scheduled start, epoch millis, if the schedule (and any hold) will act on it. */
    private fun upcomingStart(hours: KioskHours, hold: ScheduleHold?, at: ZonedDateTime): Long? {
        val change = ScheduleCalc.nextChange(hours, at)?.takeIf { it.toActive } ?: return null
        if (ScheduleDecider.desired(hours, hold, change.at) != true) return null
        return change.at.toInstant().toEpochMilli()
    }

    private fun at(now: Long): ZonedDateTime = Instant.ofEpochMilli(now).atZone(zone())

    private companion object {
        const val RETRY_DELAY = 30_000L
        const val WARNING_LEAD = 60_000L

        /** A warning alarm that fires early or late still warns if the start is this close. */
        const val WARNING_REACH = 5 * 60_000L
    }
}
