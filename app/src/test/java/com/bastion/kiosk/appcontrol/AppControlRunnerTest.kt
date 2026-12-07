package com.bastion.kiosk.appcontrol

import com.bastion.kiosk.appcontrol.AppCommand.ForceStop
import com.bastion.kiosk.appcontrol.AppCommand.GetBackgroundMode
import com.bastion.kiosk.appcontrol.AppCommand.SetBackgroundMode
import com.bastion.kiosk.appcontrol.SecureSettings.Companion.ADB_WIFI_ENABLED
import com.bastion.kiosk.provision.AllowedCommand
import com.bastion.kiosk.provision.FakeAdbShell
import com.bastion.kiosk.provision.Unauthorised
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** research R1, R4–R6, R9; data-model.md RestrictionRecord and RunStatus. */
class AppControlRunnerTest {
    private val self = "com.bastion.kiosk"
    private val log = mutableListOf<String>()
    private val settings = FakeSecureSettings(log = log).apply { values[ADB_WIFI_ENABLED] = "0" }
    private val records = FakeRestrictionStore(log)
    private val shell = FakeAdbShell().apply {
        outputs[AllowedCommand.LIST_PROCESSES] = AppFixtures.read("ps_sample.txt")
    }
    private var hasKey = true
    private var port: Int? = 40123
    private var wifi = true
    private var offScheduled = 0
    private var now = 1_000L
    private val phases = mutableListOf<RunPhase>()

    private val runner get() = AppControlRunner(
        settings = settings,
        records = records,
        shellFactory = { if (hasKey) shell.also { log += "shell" } else null },
        findPort = { port },
        onWifi = { wifi },
        scheduleDebuggingOff = { offScheduled++; log += "scheduleOff" },
        clock = { now },
        onPhase = { phases += it },
    )

    private val installed = setOf(
        self, "com.shop.menu", "com.example.chat", "com.example.news", "com.example.mail", "com.android.systemui",
    )
    private val quiet = RunInputs(
        active = true,
        quietOtherApps = true,
        ready = true,
        installed = installed,
        kioskPackages = setOf("com.shop.menu"),
        protectedPackages = setOf("com.android.systemui"),
        self = self,
    )
    private val restore = quiet.copy(active = false)

    private fun pkg(s: String) = PackageName(s)

    private fun modes(vararg pairs: Pair<String, String>) {
        pairs.forEach { (p, mode) -> shell.outputs[GetBackgroundMode(pkg(p))] = mode }
    }

    private fun defaultModes() = modes(
        "com.example.chat" to AppFixtures.read("appops_default.txt"),
        "com.example.news" to AppFixtures.read("appops_allow.txt"),
        "com.example.mail" to AppFixtures.read("appops_ignore.txt"),
    )

    // --- Wireless debugging (R1, R9) ---

    @Test fun turnsDebuggingOnOnlyIfOffAndStoresSinceFirst() = runTest {
        defaultModes()
        runner.run(quiet)
        val since = log.indexOf("onSince 1000")
        val on = log.indexOf("put $ADB_WIFI_ENABLED=1")
        assertTrue(since in 0 until on)
        assertTrue(log.indexOf("scheduleOff") in 0 until on)
        assertEquals("0", settings.values[ADB_WIFI_ENABLED])
        assertNull(records.onSince)
    }

    @Test fun leavesDebuggingOnWhenItWasAlreadyOn() = runTest {
        settings.values[ADB_WIFI_ENABLED] = "1"
        defaultModes()
        runner.run(quiet)
        assertFalse(log.any { it.startsWith("put $ADB_WIFI_ENABLED") })
        assertEquals("1", settings.values[ADB_WIFI_ENABLED])
        assertFalse(log.any { it.startsWith("onSince 1000") })
    }

    @Test fun turnsDebuggingOffAfterFailure() = runTest {
        shell.connectError = IOException("reset")
        val status = runner.run(quiet)!!
        assertEquals(RunFailure.CONNECTION_LOST, status.failure)
        assertEquals("0", settings.values[ADB_WIFI_ENABLED])
        assertNull(records.onSince)
        assertTrue(shell.closed)
    }

    @Test fun snapBackGivesNetworkNotTrusted() = runTest {
        settings.onPut = { name, value -> if (name == ADB_WIFI_ENABLED && value == "1") settings.values[name] = "0" }
        val status = runner.run(quiet)!!
        assertEquals(RunFailure.NETWORK_NOT_TRUSTED, status.failure)
        assertFalse("connect" in shell.calls.joinToString())
    }

    @Test fun noPortGivesDebuggingDidNotStart() = runTest {
        port = null
        assertEquals(RunFailure.DEBUGGING_DID_NOT_START, runner.run(quiet)!!.failure)
        assertEquals("0", settings.values[ADB_WIFI_ENABLED])
    }

    @Test fun refusedWriteGivesDebuggingDidNotStart() = runTest {
        settings.onPut = { _, _ -> }
        val s = object : SecureSettings by settings {
            override fun put(name: String, value: String?) = if (name == ADB_WIFI_ENABLED && value == "1") false else settings.put(name, value)
        }
        val r = AppControlRunner(s, records, { shell }, { port }, { wifi }, {}, { now })
        assertEquals(RunFailure.DEBUGGING_DID_NOT_START, r.run(quiet)!!.failure)
    }

    @Test fun unauthorisedConnect() = runTest {
        shell.connectError = Unauthorised(null)
        assertEquals(RunFailure.UNAUTHORISED, runner.run(quiet)!!.failure)
    }

    @Test fun noWifiTouchesNothing() = runTest {
        wifi = false
        assertEquals(RunFailure.NO_WIFI, runner.run(quiet)!!.failure)
        assertTrue(log.none { it.startsWith("put") })
        assertTrue(shell.calls.isEmpty())
    }

    @Test fun noKeyIsSetupNeeded() = runTest {
        hasKey = false
        records.record["com.example.chat"] = AppOpMode.DEFAULT
        assertEquals(RunFailure.SETUP_NEEDED, runner.run(restore)!!.failure)
        assertTrue(log.none { it.startsWith("put") })
    }

    @Test fun noPermissionIsSetupNeeded() = runTest {
        settings.writable = false
        records.record["com.example.chat"] = AppOpMode.DEFAULT
        assertEquals(RunFailure.SETUP_NEEDED, runner.run(restore)!!.failure)
    }

    @Test fun hardTimeoutHoldsAndStillTurnsOff() = runTest {
        defaultModes()
        shell.onCommand = { delay(60_000) }
        val status = runner.run(quiet)!!
        assertEquals(RunFailure.TIMEOUT, status.failure)
        assertTrue(currentTime <= 46_000)
        assertEquals("0", settings.values[ADB_WIFI_ENABLED])
        assertNull(records.onSince)
    }

    // --- quiet run (T026) ---

    @Test fun nothingToDoTouchesNothing() = runTest {
        assertNull(runner.run(restore))
        assertTrue(log.isEmpty())
    }

    @Test fun quietClosesRunningAndRestrictsTheRest() = runTest {
        defaultModes()
        val status = runner.run(quiet)!!
        assertTrue("am force-stop com.example.chat" in shell.calls)
        assertTrue("am force-stop com.example.news" in shell.calls) // :sync process
        assertFalse("am force-stop com.example.mail" in shell.calls) // not running
        assertFalse(shell.calls.any { it.startsWith("am force-stop com.shop.menu") })
        assertTrue("cmd appops set com.example.chat RUN_ANY_IN_BACKGROUND ignore" in shell.calls)
        assertTrue("cmd appops set com.example.news RUN_ANY_IN_BACKGROUND ignore" in shell.calls)
        assertFalse(shell.calls.any { it.startsWith("cmd appops set com.example.mail") })
        assertEquals(mapOf("com.example.chat" to AppOpMode.DEFAULT, "com.example.news" to AppOpMode.ALLOW), records.record)
        assertEquals(StoredStatus(RunKind.QUIET, 1_000L, closed = 2, restricted = 2, owed = 2), status)
        assertEquals(status, records.status.value)
    }

    @Test fun earlierModeIsRecordedBeforeIgnoreIsSent() = runTest {
        defaultModes()
        shell.onCommand = { c -> if (c is SetBackgroundMode) log += "send ${c.pkg}" }
        runner.run(quiet)
        listOf("com.example.chat", "com.example.news").forEach {
            val recorded = log.indexOf("record $it=${records.record[it]!!.shell}")
            val sent = log.indexOf("send $it")
            assertTrue("$it recorded at $recorded, sent at $sent", recorded in 0 until sent)
        }
    }

    @Test fun oneAppFailingDoesNotStopTheOthers() = runTest {
        defaultModes()
        shell.outputs[SetBackgroundMode(pkg("com.example.chat"), AppOpMode.IGNORE)] = "Error: Unknown package"
        val status = runner.run(quiet)!!
        assertTrue("cmd appops set com.example.news RUN_ANY_IN_BACKGROUND ignore" in shell.calls)
        assertEquals(listOf("com.example.chat"), status.failedApps)
        assertEquals(1, status.restricted)
        assertNull(status.failure)
    }

    @Test fun unreadableModeIsNotRestricted() = runTest {
        defaultModes()
        modes("com.example.news" to AppFixtures.read("appops_error.txt"))
        val status = runner.run(quiet)!!
        assertFalse(shell.calls.any { it.startsWith("cmd appops set com.example.news") })
        assertTrue("com.example.news" in status.failedApps)
    }

    @Test fun batchesHoldAtMost25Commands() = runTest {
        val many = (1..60).map { "com.example.app$it" }.toSet()
        many.forEach { shell.outputs[GetBackgroundMode(pkg(it))] = "No operations." }
        runner.run(quiet.copy(installed = installed + many))
        assertTrue(shell.batches.isNotEmpty())
        assertTrue(shell.batches.all { it.commands.size <= AppBatch.MAX })
        assertTrue(shell.batches.count { b -> b.commands.all { it is SetBackgroundMode } } >= 3)
    }

    @Test fun droppedStreamEndsTheRunAsConnectionLost() = runTest {
        defaultModes()
        // Batches: 0 = mode reads, 1 = force-stop, 2 = restrict.
        shell.batchErrors[1] = IOException("Stream closed")
        val status = runner.run(quiet)!!
        assertEquals(RunFailure.CONNECTION_LOST, status.failure)
        assertEquals("0", settings.values[ADB_WIFI_ENABLED])
    }

    @Test fun phasesRunInOrder() = runTest {
        defaultModes()
        runner.run(quiet)
        val steps = phases.filterIsInstance<RunPhase.Running>().map { it.step }.distinct()
        assertEquals(
            listOf(
                RunStep.TURNING_ON_DEBUGGING, RunStep.CONNECTING, RunStep.READING_APPS, RunStep.CLOSING,
                RunStep.RESTRICTING, RunStep.TURNING_OFF_DEBUGGING,
            ),
            steps,
        )
        assertTrue(phases.filterIsInstance<RunPhase.Running>().all { it.kind == RunKind.QUIET })
        assertEquals(RunPhase.Idle, phases.last())
    }

    // --- restore run (T033) ---

    @Test fun restoreSetsEachRecordedModeBackAndForgetsAfterSuccess() = runTest {
        records.record["com.example.chat"] = AppOpMode.DEFAULT
        records.record["com.example.news"] = AppOpMode.ALLOW
        shell.onCommand = { c -> if (c is SetBackgroundMode) log += "send ${c.pkg}" }
        val status = runner.run(restore)!!
        assertTrue("cmd appops set com.example.chat RUN_ANY_IN_BACKGROUND default" in shell.calls)
        assertTrue("cmd appops set com.example.news RUN_ANY_IN_BACKGROUND allow" in shell.calls)
        assertFalse(shell.calls.any { it.startsWith("am force-stop") || it == "LIST_PROCESSES" })
        assertTrue(log.indexOf("forget com.example.chat") > log.indexOf("send com.example.chat"))
        assertTrue(records.record.isEmpty())
        assertEquals(StoredStatus(RunKind.RESTORE, 1_000L, released = 2, owed = 0), status)
    }

    @Test fun restoreFailureKeepsTheEntryOwed() = runTest {
        records.record["com.example.chat"] = AppOpMode.DEFAULT
        records.record["com.example.news"] = AppOpMode.ALLOW
        shell.runErrors[SetBackgroundMode(pkg("com.example.news"), AppOpMode.ALLOW)] = MissingMarker(1)
        val status = runner.run(restore)!!
        assertEquals(mapOf("com.example.news" to AppOpMode.ALLOW), records.record)
        assertEquals(1, status.owed)
        assertEquals(listOf("com.example.news"), status.failedApps)
    }

    @Test fun restoreWithoutWifiLeavesEverythingOwed() = runTest {
        wifi = false
        records.record["com.example.chat"] = AppOpMode.DEFAULT
        val status = runner.run(restore)!!
        assertEquals(RunFailure.NO_WIFI, status.failure)
        assertEquals(1, status.owed)
        assertEquals(1, records.record.size)
    }

    @Test fun uninstalledRecordedAppIsDroppedWithoutAdb() = runTest {
        records.record["com.example.gone"] = AppOpMode.ALLOW
        assertNull(runner.run(restore))
        assertTrue(records.record.isEmpty())
        assertTrue(shell.calls.isEmpty())
    }

    @Test fun restorePhasesUseReleasing() = runTest {
        records.record["com.example.chat"] = AppOpMode.DEFAULT
        runner.run(restore)
        val steps = phases.filterIsInstance<RunPhase.Running>().map { it.step }.distinct()
        assertEquals(
            listOf(RunStep.TURNING_ON_DEBUGGING, RunStep.CONNECTING, RunStep.RELEASING, RunStep.TURNING_OFF_DEBUGGING),
            steps,
        )
        assertTrue(phases.filterIsInstance<RunPhase.Running>().all { it.kind == RunKind.RESTORE })
    }

    @Test fun forceStopUsesTypedCommands() = runTest {
        defaultModes()
        runner.run(quiet)
        assertTrue(shell.batches.flatMap { it.commands }.contains(ForceStop(pkg("com.example.chat"))))
    }
}
