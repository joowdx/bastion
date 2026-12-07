package com.bastion.kiosk.appcontrol

import com.bastion.kiosk.appcontrol.SecureSettings.Companion.ADB_WIFI_ENABLED
import com.bastion.kiosk.provision.AdbShell
import com.bastion.kiosk.provision.AllowedCommand
import com.bastion.kiosk.provision.Unauthorised
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

/** A step of a run (data-model.md RunStatus.phase `step`). PAIRING and CHECKING_ACCESS are setup's. */
enum class RunStep {
    TURNING_ON_DEBUGGING, CONNECTING, PAIRING, CHECKING_ACCESS, READING_APPS, CLOSING, RESTRICTING, RELEASING,
    TURNING_OFF_DEBUGGING,
}

/** The live phase (data-model.md RunStatus.phase), shown by the admin home (FR-018). */
sealed interface RunPhase {
    data object Idle : RunPhase
    /** A run is owed but the job waits for Wi-Fi (contracts/admin-ui.md "Waiting for Wi-Fi"). */
    data class Waiting(val kind: RunKind) : RunPhase
    data class Running(val kind: RunKind, val step: RunStep) : RunPhase
}

/** What one run needs to know about the device, gathered just before it. */
data class RunInputs(
    val active: Boolean,
    val quietOtherApps: Boolean,
    /** data-model.md AppControlSetup.ready. */
    val ready: Boolean,
    val installed: Set<String>,
    val kioskPackages: Set<String>,
    val protectedPackages: Set<String>,
    val self: String,
)

/**
 * One quiet or restore run (research R1, R4–R6, R9). It turns Wireless debugging on only if it
 * was off, connects to 127.0.0.1 with the stored key, reconciles the plan, and always turns
 * debugging back off if it turned it on, within a hard [timeoutMs].
 */
class AppControlRunner(
    private val settings: SecureSettings,
    private val records: RestrictionStore,
    /** A new connection with the stored key, or null when there is no key. */
    private val shellFactory: () -> AdbShell?,
    /** The Wireless debugging connect port (`AdbPortFinder.connectPort`), or null. */
    private val findPort: suspend () -> Int?,
    private val onWifi: () -> Boolean,
    /** Schedules the 60 s debugging-off watchdog job (research R9). */
    private val scheduleDebuggingOff: () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onPhase: (RunPhase) -> Unit = {},
    private val timeoutMs: Long = TIMEOUT_MS,
) {
    private class RunFailed(val failure: RunFailure) : Exception()

    /** Counts gathered during a run. */
    private class Tally {
        var closed = 0
        var restricted = 0
        var released = 0
        val failedApps = linkedSetOf<String>()
    }

    /** Runs once. Returns the stored status, or null when there was nothing to do. */
    suspend fun run(inputs: RunInputs): StoredStatus? {
        val recorded = records.restricted()
        // Uninstalled apps leave the record without adb (data-model.md QuietPlan.drop).
        (recorded.keys - inputs.installed).forEach { records.forget(it) }
        val first = QuietPlanner.plan(quietInputs(inputs, recorded.filterKeys { it in inputs.installed }, emptySet(), emptyMap()))
        val wantsQuiet = first.quietSet.isNotEmpty()
        if (!wantsQuiet && first.release.isEmpty()) return null
        val kind = if (wantsQuiet) RunKind.QUIET else RunKind.RESTORE
        val tally = Tally()
        val failure = try {
            if (!settings.canWrite()) throw RunFailed(RunFailure.SETUP_NEEDED)
            val shell = shellFactory() ?: throw RunFailed(RunFailure.SETUP_NEEDED)
            if (!onWifi()) {
                shell.close()
                throw RunFailed(RunFailure.NO_WIFI)
            }
            withDebugging(kind, shell) { reconcile(kind, inputs, shell, tally) }
            null
        } catch (e: RunFailed) {
            e.failure
        } finally {
            onPhase(RunPhase.Idle)
        }
        val status = StoredStatus(
            lastKind = kind,
            lastFinishedAt = clock(),
            closed = tally.closed,
            restricted = tally.restricted,
            released = tally.released,
            owed = records.restricted().size,
            failedApps = tally.failedApps.toList(),
            failure = failure,
        )
        records.saveStatus(status)
        return status
    }

    /** Debugging on (if off), [block] under the hard timeout, then debugging off again. */
    private suspend fun withDebugging(kind: RunKind, shell: AdbShell, block: suspend () -> Unit) {
        var turnedOn = false
        try {
            withTimeout(timeoutMs) {
                onPhase(RunPhase.Running(kind, RunStep.TURNING_ON_DEBUGGING))
                if (settings.get(ADB_WIFI_ENABLED) != ON) {
                    records.setDebuggingOnSince(clock())
                    scheduleDebuggingOff()
                    turnedOn = true
                    if (!settings.put(ADB_WIFI_ENABLED, ON)) throw RunFailed(RunFailure.DEBUGGING_DID_NOT_START)
                    // An untrusted network makes Android put the setting straight back (research R1).
                    repeat(SNAP_CHECKS) {
                        delay(SNAP_STEP_MS)
                        if (settings.get(ADB_WIFI_ENABLED) != ON) throw RunFailed(RunFailure.NETWORK_NOT_TRUSTED)
                    }
                }
                val port = findPort()
                if (settings.get(ADB_WIFI_ENABLED) != ON) throw RunFailed(RunFailure.NETWORK_NOT_TRUSTED)
                if (port == null) throw RunFailed(RunFailure.DEBUGGING_DID_NOT_START)
                onPhase(RunPhase.Running(kind, RunStep.CONNECTING))
                try {
                    shell.connect(port)
                } catch (_: Unauthorised) {
                    throw RunFailed(RunFailure.UNAUTHORISED)
                }
                block()
            }
        } catch (_: TimeoutCancellationException) {
            throw RunFailed(RunFailure.TIMEOUT)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RunFailed) {
            throw e
        } catch (_: IOException) {
            throw RunFailed(RunFailure.CONNECTION_LOST)
        } finally {
            withContext(NonCancellable) {
                runCatching { shell.close() }
                if (turnedOn) {
                    onPhase(RunPhase.Running(kind, RunStep.TURNING_OFF_DEBUGGING))
                    settings.put(ADB_WIFI_ENABLED, OFF)
                    records.setDebuggingOnSince(null)
                }
            }
        }
    }

    private suspend fun reconcile(kind: RunKind, inputs: RunInputs, shell: AdbShell, tally: Tally) {
        val recorded = records.restricted()
        var running = emptySet<String>()
        var modes = emptyMap<String, AppOpMode>()
        val quietSet = QuietPlanner.quietSet(quietInputs(inputs, recorded, emptySet(), emptyMap()))
        if (quietSet.isNotEmpty()) {
            onPhase(RunPhase.Running(kind, RunStep.READING_APPS))
            running = Parsers.runningPackages(shell.run(AllowedCommand.LIST_PROCESSES), inputs.installed)
            modes = readModes(shell, quietSet - recorded.keys, tally)
        }
        val plan = QuietPlanner.plan(quietInputs(inputs, recorded, running, modes))

        if (plan.stop.isNotEmpty()) {
            onPhase(RunPhase.Running(kind, RunStep.CLOSING))
            tally.closed += send(shell, plan.stop, tally) { AppCommand.ForceStop(it) }.size
        }
        if (plan.restrict.isNotEmpty()) {
            onPhase(RunPhase.Running(kind, RunStep.RESTRICTING))
            // Each app's earlier mode is recorded before its ignore is sent (FR-006). A failed
            // set keeps its entry: restoring the earlier mode later is harmless.
            for (chunk in plan.restrict.sorted().chunked(AppBatch.MAX)) {
                chunk.forEach { records.record(it, modes.getValue(it)) }
                tally.restricted += send(shell, chunk, tally) { AppCommand.SetBackgroundMode(it, AppOpMode.IGNORE) }.size
            }
        }
        if (plan.release.isNotEmpty()) {
            onPhase(RunPhase.Running(kind, RunStep.RELEASING))
            val done = send(shell, plan.release, tally) { AppCommand.SetBackgroundMode(it, recorded.getValue(it.value)) }
            done.forEach { records.forget(it) }
            tally.released += done.size
        }
    }

    private suspend fun readModes(shell: AdbShell, packages: Set<String>, tally: Tally): Map<String, AppOpMode> {
        val modes = mutableMapOf<String, AppOpMode>()
        val names = valid(packages, tally)
        for (batch in AppBatch.chunked(names.map { AppCommand.GetBackgroundMode(it) })) {
            shell.runBatch(batch).forEachIndexed { i, result ->
                val pkg = batch.commands[i].pkg.value
                val mode = result.getOrNull()?.let(Parsers::backgroundMode)
                if (mode == null) tally.failedApps += pkg else modes[pkg] = mode
            }
        }
        return modes
    }

    /** Sends one command per package in batches; returns the packages whose command succeeded. */
    private suspend fun send(
        shell: AdbShell,
        packages: Collection<String>,
        tally: Tally,
        command: (PackageName) -> AppCommand,
    ): List<String> {
        val ok = mutableListOf<String>()
        for (batch in AppBatch.chunked(valid(packages, tally).map(command))) {
            shell.runBatch(batch).forEachIndexed { i, result ->
                val pkg = batch.commands[i].pkg.value
                if (result.getOrNull()?.let(Parsers::setSucceeded) == true) ok += pkg else tally.failedApps += pkg
            }
        }
        return ok
    }

    private fun valid(packages: Collection<String>, tally: Tally): List<PackageName> =
        packages.sorted().mapNotNull { p -> PackageName.orNull(p).also { if (it == null) tally.failedApps += p } }

    private suspend fun quietInputs(
        inputs: RunInputs,
        recorded: Map<String, AppOpMode>,
        running: Set<String>,
        modes: Map<String, AppOpMode>,
    ) = QuietInputs(
        active = inputs.active,
        quietOtherApps = inputs.quietOtherApps,
        noAnimations = false,
        ready = inputs.ready,
        installed = inputs.installed,
        running = running,
        kioskPackages = inputs.kioskPackages,
        protectedPackages = inputs.protectedPackages,
        self = inputs.self,
        recorded = recorded,
        modes = modes,
        animationsSaved = records.animationScales() != null,
    )

    companion object {
        /** research R9: every run ends within this, well inside the 60 s watchdog. */
        const val TIMEOUT_MS = 45_000L
        private const val ON = "1"
        private const val OFF = "0"
        private const val SNAP_CHECKS = 10
        private const val SNAP_STEP_MS = 200L
    }
}
