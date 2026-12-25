package com.bastion.kiosk.schedule

import com.bastion.kiosk.boot.BootAction
import com.bastion.kiosk.boot.BootDecider
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.orOnIoError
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

    /** As `KioskController.start`: the problems, empty when on, or null when it did nothing. */
    suspend fun start(source: SwitchSource): List<StartProblem>?
    suspend fun stop(source: SwitchSource)
}

/** The stored config and ScheduleState; KioskConfigStore behind a seam for tests. */
interface ScheduleStore {
    suspend fun config(): KioskConfig
    suspend fun scheduleState(): ScheduleState

    /** A hold that can't be written is kept in memory: [scheduleState] has it either way. */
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
     * Starts or stops kiosk to match the schedule, and sets the alarms. With [afterBoot] the
     * schedule makes the boot decision (FR-018) and the decided action is returned; a reboot
     * cleared the alarms, so they are set again. With [atAppStart] a start that was already
     * skipped in this window isn't tried again: opening Bastion to set the missing PIN must not
     * turn kiosk on.
     */
    suspend fun reconcile(
        now: Long = clock(),
        afterBoot: Boolean = false,
        atAppStart: Boolean = false,
    ): BootAction? = orOnIoError(null, TAG, "reconcile") {
        run { reconcileLocked(now, afterBoot, atAppStart) }
    }

    /**
     * After a manual start or stop has run (research R8): writes a hold when it goes against the
     * schedule and clears it otherwise, clears a skipped start on a start, then reschedules. The
     * store keeps a hold it can't write in memory, so no reconcile undoes the admin's choice.
     */
    suspend fun recordManual(active: Boolean, now: Long = clock()) = orOnIoError(Unit, TAG, "hold") {
        run {
            val state = store.scheduleState()
            if (active && state.skipped != null) save { store.setSkipped(null) }
            val hold = ScheduleDecider.holdFor(store.config().kioskHours, active, at(now))
            if (hold != state.hold) store.setHold(hold)
            reconcileLocked(now)
        }
    }

    /**
     * Runs [edit], which may replace the kiosk hours (a configuration import), without letting the
     * new hours start or stop kiosk by themselves: if they want the other state now, a hold keeps
     * the current one until their next change, as a manual switch would. An earlier hold is
     * replaced or cleared, since it was a choice against the hours that are gone. What [edit]
     * throws reaches the caller, with the hold untouched. [edit] must not start or stop kiosk:
     * a manual switch waits for this mutex.
     */
    suspend fun keepingState(edit: suspend () -> Unit) = run {
        val active = switcher.isActive()
        edit()
        val hours = store.config().kioskHours
        val state = store.scheduleState()
        if (!hours.enabled) {
            turnedOff(state)
        } else {
            val at = at(clock())
            val hold = ScheduleDecider.holdFor(hours, active, at)
            if (hold != state.hold) store.setHold(hold)
            setChangeAlarm(hours, at)
            setWarningAlarm(hours, hold, at)
        }
    }

    /** The WARNING alarm: "Kiosk starts in 1 minute", only while kiosk is off (FR-016). */
    suspend fun onWarning(now: Long = clock()) = orOnIoError(Unit, TAG, "warning") {
        run {
            val start = upcomingStart(store.config().kioskHours, store.scheduleState().hold, at(now))
            if (start != null && !switcher.isActive() && start - now <= WARNING_REACH) {
                notifier.showWarning(start)
            }
        }
    }

    private suspend fun <T> run(block: suspend () -> T): T =
        withContext(NonCancellable + io) { mutex.withLock { block() } }

    /** A write of the skipped start, which switching kiosk must not wait on; the next reconcile redoes it. */
    private suspend fun save(write: suspend () -> Unit) = orOnIoError(Unit, TAG, "state", write)

    private suspend fun reconcileLocked(
        now: Long,
        afterBoot: Boolean = false,
        atAppStart: Boolean = false,
    ): BootAction? {
        val config = store.config()
        val hours = config.kioskHours
        val state = store.scheduleState()
        if (!hours.enabled) {
            turnedOff(state)
            return null
        }
        val at = at(now)
        val hold = ScheduleDecider.currentHold(hours, state.hold, at)
        if (hold != state.hold) store.setHold(hold)
        val desired = ScheduleDecider.desired(hours, hold, at) ?: return null
        // Before the switch: if Bastion dies during it, the next change still wakes it.
        setChangeAlarm(hours, at)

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
            val skipped = atAppStart && ScheduleDecider.alreadySkipped(hours, state.skipped, at)
            if (desired && !active && !skipped) retry = start(SwitchSource.SCHEDULE, now)
            if (!desired && active) {
                switcher.stop(SwitchSource.SCHEDULE)
                retry = switcher.isActive() // still on: another switch was running
            }
        }

        if (retry) alarms.set(AlarmKind.RETRY, now + RETRY_DELAY) else alarms.cancel(AlarmKind.RETRY)
        setWarningAlarm(hours, hold, at)
        return action
    }

    /** Kiosk hours are off: nothing of theirs stays behind. */
    private suspend fun turnedOff(state: ScheduleState) {
        AlarmKind.entries.forEach(alarms::cancel)
        notifier.hideWarning()
        if (state.hold != null) store.setHold(null)
        if (state.skipped != null) save { store.setSkipped(null) }
    }

    /** A hold always ends at the next change, so one alarm covers both. */
    private fun setChangeAlarm(hours: KioskHours, at: ZonedDateTime) {
        val change = ScheduleCalc.nextChange(hours, at)
        if (change == null) alarms.cancel(AlarmKind.CHANGE)
        else alarms.set(AlarmKind.CHANGE, change.at.toInstant().toEpochMilli())
    }

    private suspend fun setWarningAlarm(hours: KioskHours, hold: ScheduleHold?, at: ZonedDateTime) {
        val start = upcomingStart(hours, hold, at)
        if (start != null && !switcher.isActive()) {
            alarms.set(AlarmKind.WARNING, start - WARNING_LEAD)
        } else {
            alarms.cancel(AlarmKind.WARNING)
            notifier.hideWarning()
        }
    }

    /**
     * Starts kiosk; true when it must be retried: another switch was running, or the state couldn't
     * be saved.
     */
    private suspend fun start(source: SwitchSource, now: Long): Boolean {
        val problems = switcher.start(source) ?: return true
        if (problems.isEmpty()) {
            if (store.scheduleState().skipped != null) save { store.setSkipped(null) }
            notifier.hideWarning()
        } else {
            skip(problems, now)
        }
        return false
    }

    /** A scheduled start that can't happen: kiosk stays off and the admin home says why (FR-019). */
    private suspend fun skip(problems: List<StartProblem>, now: Long) {
        save { store.setSkipped(SkippedStart(now, problems)) }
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
        const val TAG = "Bastion.Schedule"
        const val RETRY_DELAY = 30_000L
        const val WARNING_LEAD = 60_000L

        /** A warning alarm that fires early or late still warns if the start is this close. */
        const val WARNING_REACH = 5 * 60_000L
    }
}
