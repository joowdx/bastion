package com.bastion.kiosk.config

import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.boot.AppStart
import com.bastion.kiosk.exit.FakeExitNotifier
import com.bastion.kiosk.schedule.AlarmKind
import com.bastion.kiosk.schedule.FakeAlarmScheduler
import com.bastion.kiosk.schedule.FakeSwitcher
import com.bastion.kiosk.schedule.KioskHours
import com.bastion.kiosk.schedule.KioskSchedule
import com.bastion.kiosk.schedule.ScheduleHold
import com.bastion.kiosk.schedule.StoreScheduleStore
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The store on a real file: damaged data and failed writes (001 research R10). */
class KioskConfigStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file by lazy { File(folder.root, "bastion.preferences_pb") }
    private val data by lazy { FlakyDataStore.on(file, scope) }
    private val store by lazy { KioskConfigStore(data) }

    @After fun close() = scope.cancel()

    @Test fun `a damaged file reads as a new install`() = runBlocking {
        file.writeBytes(ByteArray(512) { (it * 31 + 7).toByte() })
        assertEquals(KioskConfig(), store.config())
        assertFalse(store.state().active)
        assertFalse(store.hasPin.first())
        assertEquals(AppStart.NEVER, store.handledBootCount())
        // And it can be written again.
        store.setPin("4821")
        assertTrue(PinHasher.verify("4821", store.pinHash()!!))
    }

    @Test fun `one failed write is tried again`() = runBlocking {
        data.failWrites = 1
        assertTrue(store.setActive(true, now = 5))
        assertEquals(1, data.writes)
        assertEquals(KioskState(active = true, changedAt = 5, previousLauncher = null), store.state())
    }

    @Test fun `an off that can't be saved is off from memory`() = runBlocking {
        store.setPreviousLauncher("com.launcher/.Home")
        assertTrue(store.setActive(true, now = 1))
        data.failWrites = 2
        assertTrue(store.setActive(false, now = 9))
        assertEquals(KioskState(active = false, changedAt = 9, previousLauncher = "com.launcher/.Home"), store.state())
    }

    @Test fun `a later write replaces the state in memory`() = runBlocking {
        store.setActive(true)
        data.failWrites = 2
        store.setActive(false)
        assertTrue(store.setActive(true, now = 20))
        assertTrue(store.state().active)
        store.setActive(false, now = 30)
        assertEquals(30L, store.state().changedAt)
        assertEquals(false, KioskConfigStore(data).state().active) // the file agrees
    }

    @Test fun `an on that can't be saved is refused`() = runBlocking {
        data.failWrites = 2
        assertFalse(store.setActive(true))
        assertFalse(store.state().active)
    }

    @Test fun `an on that is already saved needs no write, as at boot`() = runBlocking {
        store.setActive(true)
        data.failWrites = 2
        assertTrue(store.setActive(true))
        assertTrue(store.state().active)
        // Also after an off that only memory knows: the file still says on.
        data.failWrites = 4
        store.setActive(false)
        assertTrue(store.setActive(true))
        assertTrue(store.state().active)
    }

    @Test fun `an unreadable file still accepts off and refuses on`() = runBlocking {
        data.failReads = true
        assertTrue(store.setActive(false))
        assertFalse(store.setActive(true))
        data.failReads = false
        assertFalse(store.state().active)
    }

    @Test fun `granted apps survive an import and are never exported`() = runBlocking {
        assertEquals(emptySet<String>(), store.grantedApps())
        store.setGrantedApps(setOf("a", "b"))
        store.importConfig(KioskConfig(allowedPackages = listOf("c")), pin = null)
        assertEquals(setOf("a", "b"), store.grantedApps())
        assertEquals(KioskConfig(allowedPackages = listOf("c")), store.exportBundle().config)
    }

    @Test fun `setting a pin clears the lockout`() = runBlocking {
        val lockedOut = PinGate.Attempts(failed = 5, lockoutUntil = 99_000)
        assertNull(store.pinHash())
        store.setAttempts(lockedOut)
        store.setPin("4821")
        assertNotNull(store.pinHash())
        assertEquals(PinGate.Attempts(), store.attempts())
        store.setAttempts(lockedOut)
        store.clearPin()
        assertNull(store.pinHash())
        assertEquals(PinGate.Attempts(), store.attempts())
    }

    @Test fun `a hold that can't be saved is kept in memory until a write works`() = runBlocking {
        val hold = ScheduleHold(active = false, until = 50)
        data.failWrites = 1
        store.setScheduleHold(hold)
        assertEquals(hold, store.scheduleState().hold)
        store.setScheduleHold(null)
        assertNull(store.scheduleState().hold)

        store.setScheduleHold(hold)
        data.failWrites = 1
        store.setScheduleHold(null)
        assertNull(store.scheduleState().hold)
    }

    // --- Kiosk hours on full storage (009 research R8) ---

    private val switcher = FakeSwitcher()
    private val alarms = FakeAlarmScheduler()
    private val schedule by lazy {
        KioskSchedule(
            StoreScheduleStore(store), switcher, alarms, FakeExitNotifier(),
            Dispatchers.Unconfined, { ZoneId.of("UTC") }, { at(10) },
        )
    }

    /** Monday 2026-12-07, inside the default kiosk hours at 10:00. */
    private fun at(hour: Int, min: Int = 0) =
        LocalDateTime.of(2026, 12, 7, hour, min).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test fun `kiosk hours don't undo a manual stop that can't be saved`() = runBlocking {
        store.updateConfig { it.copy(kioskHours = KioskHours(enabled = true)) }
        data.failWrites = 100
        schedule.recordManual(active = false, now = at(10))
        schedule.reconcile(at(10, 5))
        data.failWrites = 0
        schedule.reconcile(at(10, 10))
        assertEquals(emptyList<String>(), switcher.calls)
        assertTrue(AlarmKind.CHANGE in alarms.alarms)
    }

    @Test fun `a scheduled stop doesn't depend on writing the state`() = runBlocking {
        store.updateConfig { it.copy(kioskHours = KioskHours(enabled = true)) }
        store.setScheduleHold(ScheduleHold(active = true, until = at(8)))
        switcher.active = true
        data.failWrites = 100
        schedule.reconcile(at(18))
        assertEquals(listOf("stop:SCHEDULE"), switcher.calls)
        assertTrue(AlarmKind.CHANGE in alarms.alarms)
    }
}
