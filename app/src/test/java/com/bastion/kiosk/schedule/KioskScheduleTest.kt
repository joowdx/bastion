package com.bastion.kiosk.schedule

import com.bastion.kiosk.boot.BootAction
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.exit.FakeExitNotifier
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.policy.SwitchSource
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T028: KioskSchedule.reconcile and recordManual against fakes (research R7, R8; FR-014–FR-019). */
class KioskScheduleTest {
    private val zone = ZoneId.of("UTC")
    private val minute = 60_000L

    /** Monday 2026-12-07 at [hour]:[min], epoch millis. */
    private fun mon(hour: Int, min: Int = 0, plusDays: Long = 0) =
        ZonedDateTime.of(LocalDateTime.of(2026, 12, 7, hour, min), zone).plusDays(plusDays).toInstant().toEpochMilli()

    private class FakeStore(var config: KioskConfig) : ScheduleStore {
        var state = ScheduleState()
        override suspend fun config() = config
        override suspend fun scheduleState() = state
        override suspend fun setHold(hold: ScheduleHold?) { state = state.copy(hold = hold) }
        override suspend fun setSkipped(skipped: SkippedStart?) { state = state.copy(skipped = skipped) }
    }

    private class FakeSwitcher(var active: Boolean = false) : KioskSwitcher {
        val calls = mutableListOf<String>()
        var problems: List<StartProblem> = emptyList()
        var busy = false
        var owner = true

        override suspend fun isActive() = active
        override suspend fun isDeviceOwner() = owner
        override suspend fun startProblems() = problems
        override suspend fun start(source: SwitchSource): List<StartProblem>? {
            calls += "start:$source"
            if (busy) return null
            if (problems.isEmpty()) active = true
            return problems
        }
        override suspend fun stop(source: SwitchSource) {
            calls += "stop:$source"
            if (!busy) active = false
        }
    }

    private class Rig(hours: KioskHours = KioskHours(enabled = true), active: Boolean = false) {
        val store = FakeStore(KioskConfig(kioskHours = hours))
        val switcher = FakeSwitcher(active)
        val alarms = FakeAlarmScheduler()
        val notifier = FakeExitNotifier()
        val schedule = KioskSchedule(store, switcher, alarms, notifier, Dispatchers.Unconfined, zone = { ZoneId.of("UTC") })
    }

    @Test fun `starts when desired on and off`() = runTest {
        val r = Rig()
        r.schedule.reconcile(mon(8))
        assertEquals(listOf("start:SCHEDULE"), r.switcher.calls)
        assertTrue(r.switcher.active)
        assertTrue("hideWarning" in r.notifier.calls)
    }

    @Test fun `stops when desired off and on`() = runTest {
        val r = Rig(active = true)
        r.schedule.reconcile(mon(18))
        assertEquals(listOf("stop:SCHEDULE"), r.switcher.calls)
        assertFalse(r.switcher.active)
    }

    @Test fun `does nothing when they match`() = runTest {
        val on = Rig(active = true)
        on.schedule.reconcile(mon(12))
        val off = Rig(active = false)
        off.schedule.reconcile(mon(20))
        assertTrue(on.switcher.calls.isEmpty())
        assertTrue(off.switcher.calls.isEmpty())
    }

    @Test fun `schedules the next change and the warning only while off`() = runTest {
        val r = Rig()
        r.schedule.reconcile(mon(6))
        assertEquals(mon(8), r.alarms.alarms[AlarmKind.CHANGE])
        assertEquals(mon(8) - minute, r.alarms.alarms[AlarmKind.WARNING])

        r.schedule.reconcile(mon(8)) // starts
        assertEquals(mon(18), r.alarms.alarms[AlarmKind.CHANGE])
        assertNull(r.alarms.alarms[AlarmKind.WARNING])

        // On outside the window (held by hand): the next change is a start, but kiosk is on.
        val held = Rig(active = true)
        held.store.state = ScheduleState(hold = ScheduleHold(active = true, until = mon(8, plusDays = 1)))
        held.schedule.reconcile(mon(20))
        assertEquals(mon(8, plusDays = 1), held.alarms.alarms[AlarmKind.CHANGE])
        assertNull(held.alarms.alarms[AlarmKind.WARNING])
    }

    @Test fun `the warning shows only while kiosk is off and a start is near`() = runTest {
        val r = Rig()
        r.schedule.onWarning(mon(7, 59))
        assertEquals(mon(8), r.notifier.warningAt)

        val on = Rig(active = true)
        on.store.state = ScheduleState(hold = ScheduleHold(active = true, until = mon(8)))
        on.schedule.onWarning(mon(7, 59))
        assertNull(on.notifier.warningAt)

        // Late: the start already passed, so no warning.
        val late = Rig()
        late.schedule.onWarning(mon(8, 1))
        assertNull(late.notifier.warningAt)

        // Off: nothing.
        val off = Rig(hours = KioskHours(enabled = false))
        off.schedule.onWarning(mon(7, 59))
        assertNull(off.notifier.warningAt)
    }

    @Test fun `cancels alarms when hours are off`() = runTest {
        val r = Rig()
        r.schedule.reconcile(mon(6))
        assertTrue(r.alarms.alarms.isNotEmpty())
        r.store.config = r.store.config.copy(kioskHours = KioskHours(enabled = false))
        r.schedule.reconcile(mon(6, 30))
        assertTrue(r.alarms.alarms.isEmpty())
        assertTrue(r.switcher.calls.isEmpty())
    }

    @Test fun `a failed start records the skip, hides the warning and stays off`() = runTest {
        val r = Rig()
        r.switcher.problems = listOf(StartProblem.NO_PIN)
        r.schedule.reconcile(mon(8))
        assertFalse(r.switcher.active)
        assertEquals(SkippedStart(mon(8), listOf(StartProblem.NO_PIN)), r.store.state.skipped)
        assertTrue("hideWarning" in r.notifier.calls)
        // The next change is the window's end; nothing is retried.
        assertEquals(mon(18), r.alarms.alarms[AlarmKind.CHANGE])
        assertNull(r.alarms.alarms[AlarmKind.RETRY])
    }

    @Test fun `the skip clears on the next successful start`() = runTest {
        val r = Rig()
        r.store.state = ScheduleState(skipped = SkippedStart(mon(8), listOf(StartProblem.NO_PIN)))
        r.schedule.reconcile(mon(9))
        assertTrue(r.switcher.active)
        assertNull(r.store.state.skipped)
    }

    @Test fun `the skip clears on any manual start`() = runTest {
        val r = Rig(active = true)
        r.store.state = ScheduleState(skipped = SkippedStart(mon(8), listOf(StartProblem.NO_PIN)))
        r.schedule.recordManual(active = true, now = mon(20))
        assertNull(r.store.state.skipped)
    }

    @Test fun `turning hours off clears the skip and the hold`() = runTest {
        val r = Rig(hours = KioskHours(enabled = false))
        r.store.state = ScheduleState(
            hold = ScheduleHold(false, mon(18)),
            skipped = SkippedStart(mon(8), listOf(StartProblem.NO_PIN)),
        )
        r.schedule.reconcile(mon(10))
        assertEquals(ScheduleState(), r.store.state)
    }

    @Test fun `a manual stop in the window holds until its end`() = runTest {
        val r = Rig(active = false) // the controller already stopped
        r.schedule.recordManual(active = false, now = mon(10))
        assertEquals(ScheduleHold(active = false, until = mon(18)), r.store.state.hold)
        assertTrue(r.switcher.calls.isEmpty()) // not restarted
        assertEquals(mon(18), r.alarms.alarms[AlarmKind.CHANGE])

        // A late alarm inside the window does not restart it.
        r.schedule.reconcile(mon(12))
        assertTrue(r.switcher.calls.isEmpty())

        // At the window's end the hold expires; kiosk stays off; the next start is tomorrow.
        r.schedule.reconcile(mon(18))
        assertNull(r.store.state.hold)
        assertTrue(r.switcher.calls.isEmpty())
        assertEquals(mon(8, plusDays = 1), r.alarms.alarms[AlarmKind.CHANGE])

        r.schedule.reconcile(mon(8, plusDays = 1))
        assertEquals(listOf("start:SCHEDULE"), r.switcher.calls)
    }

    @Test fun `a manual start outside the window holds until the next start`() = runTest {
        val r = Rig(active = true)
        r.schedule.recordManual(active = true, now = mon(20))
        assertEquals(ScheduleHold(active = true, until = mon(8, plusDays = 1)), r.store.state.hold)
        r.schedule.reconcile(mon(23))
        assertTrue(r.switcher.calls.isEmpty())
        // The hold ends at the next start; kiosk stays on through the window and stops at its end.
        r.schedule.reconcile(mon(8, plusDays = 1))
        assertTrue(r.switcher.calls.isEmpty())
        assertNull(r.store.state.hold)
        r.schedule.reconcile(mon(18, plusDays = 1))
        assertEquals(listOf("stop:SCHEDULE"), r.switcher.calls)
    }

    @Test fun `a manual action that agrees with the schedule clears the hold`() = runTest {
        val r = Rig(active = true)
        r.store.state = ScheduleState(hold = ScheduleHold(active = false, until = mon(18)))
        r.schedule.recordManual(active = true, now = mon(10))
        assertNull(r.store.state.hold)

        val off = Rig(active = false)
        off.store.state = ScheduleState(hold = ScheduleHold(active = true, until = mon(8, plusDays = 1)))
        off.schedule.recordManual(active = false, now = mon(20))
        assertNull(off.store.state.hold)
    }

    @Test fun `manual actions write no hold while hours are off`() = runTest {
        val r = Rig(hours = KioskHours(enabled = false), active = false)
        r.schedule.recordManual(active = false, now = mon(10))
        assertNull(r.store.state.hold)
        assertTrue(r.alarms.alarms.isEmpty())
    }

    @Test fun `a busy start sets a retry and the retry reconciles again`() = runTest {
        val r = Rig()
        r.switcher.busy = true
        r.schedule.reconcile(mon(8))
        assertEquals(mon(8) + 30_000, r.alarms.alarms[AlarmKind.RETRY])
        assertNull(r.store.state.skipped)

        r.switcher.busy = false
        r.schedule.reconcile(mon(8) + 30_000)
        assertTrue(r.switcher.active)
        assertNull(r.alarms.alarms[AlarmKind.RETRY])
    }

    @Test fun `a busy stop sets a retry`() = runTest {
        val r = Rig(active = true)
        r.switcher.busy = true
        r.schedule.reconcile(mon(18))
        assertEquals(mon(18) + 30_000, r.alarms.alarms[AlarmKind.RETRY])
    }

    @Test fun `after boot the schedule replaces boot behaviour and sets the alarms again`() = runTest {
        val r = Rig()
        r.store.config = r.store.config.copy(bootBehavior = BootBehavior.OFF)
        assertEquals(BootAction.START_KIOSK, r.schedule.reconcile(mon(9), afterBoot = true))
        assertEquals(listOf("start:BOOT"), r.switcher.calls)
        assertEquals(mon(18), r.alarms.alarms[AlarmKind.CHANGE])

        val out = Rig(active = true)
        out.store.config = out.store.config.copy(bootBehavior = BootBehavior.ALWAYS_KIOSK)
        assertEquals(BootAction.STAY_OFF, out.schedule.reconcile(mon(20), afterBoot = true))
        assertEquals(listOf("stop:BOOT"), out.switcher.calls)
        assertEquals(mon(8, plusDays = 1), out.alarms.alarms[AlarmKind.CHANGE])
        assertEquals(mon(8, plusDays = 1) - minute, out.alarms.alarms[AlarmKind.WARNING])
    }

    @Test fun `after boot an unstartable scheduled start is skipped, not an admin screen`() = runTest {
        val r = Rig()
        r.switcher.problems = listOf(StartProblem.NO_APPS)
        assertEquals(BootAction.STAY_OFF, r.schedule.reconcile(mon(9), afterBoot = true))
        assertEquals(listOf("stop:BOOT"), r.switcher.calls)
        assertEquals(SkippedStart(mon(9), listOf(StartProblem.NO_APPS)), r.store.state.skipped)
    }

    @Test fun `after boot a hold still applies`() = runTest {
        val r = Rig()
        r.store.state = ScheduleState(hold = ScheduleHold(active = false, until = mon(18)))
        assertEquals(BootAction.STAY_OFF, r.schedule.reconcile(mon(9), afterBoot = true))
        assertNull(r.store.state.skipped)
    }

    @Test fun `duplicate and late alarms are harmless`() = runTest {
        val r = Rig()
        r.schedule.reconcile(mon(8))
        r.schedule.reconcile(mon(8))
        r.schedule.reconcile(mon(8, 5))
        assertEquals(listOf("start:SCHEDULE"), r.switcher.calls)
        // A WARNING alarm that arrives after the start shows nothing.
        r.schedule.onWarning(mon(8, 1))
        assertNull(r.notifier.warningAt)
    }

    @Test fun `the change alarm never lands after the hold ends`() = runTest {
        // A hold from an older schedule that ends before the current next change.
        val r = Rig()
        r.store.state = ScheduleState(hold = ScheduleHold(active = false, until = mon(12)))
        r.schedule.reconcile(mon(10))
        assertEquals(mon(12), r.alarms.alarms[AlarmKind.CHANGE])
    }
}
