package com.bastion.kiosk.appcontrol

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.policy.KioskController
import com.bastion.kiosk.provision.AdbPortFinder
import com.bastion.kiosk.provision.LibAdbShell
import com.bastion.kiosk.provision.StoredAdbKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The process-wide app control (006 plan): the runner, the live [phase], one run at a time, and
 * the Wi-Fi-gated [AppControlJob] scheduling (research R7, R9, R10). Created in `BastionApp`.
 *
 * Nothing here is awaited by kiosk start or stop: they only change stored state, and the
 * collector in `BastionApp` calls [schedule] (FR-008, SC-002).
 */
class AppControl(
    context: Context,
    private val store: KioskConfigStore,
    private val controller: KioskController,
    private val scope: CoroutineScope,
) {
    private val app = context.applicationContext
    private val self = app.packageName
    val settings: SecureSettings = GlobalSecureSettings(app)
    val records: RestrictionStore = DataStoreRestrictionStore(app)
    val key = StoredAdbKey(app)
    val animations = Animations(settings, records)
    private val ports = AdbPortFinder(app)
    private val gatherer = ProtectedAppsGatherer(app)
    private val jobs = app.getSystemService(JobScheduler::class.java)
    private val mutex = Mutex()
    @Volatile private var dirty = false

    private val _phase = MutableStateFlow<RunPhase>(RunPhase.Idle)

    /** data-model.md RunStatus.phase; drives the admin home progress (FR-018). */
    val phase: StateFlow<RunPhase> = _phase.asStateFlow()

    /** The stored part of data-model.md RunStatus. */
    val status: Flow<StoredStatus> get() = records.status

    private val runner = AppControlRunner(
        settings = settings,
        records = records,
        shellFactory = { key.load()?.let { keys -> LibAdbShell { keys } } },
        findPort = { ports.connectPort() },
        onWifi = ::onWifi,
        scheduleDebuggingOff = ::scheduleDebuggingOff,
        onPhase = {
            if (_phase.value != it) Log.i(TAG, "phase $it")
            _phase.value = it
        },
    )

    /** data-model.md AppControlSetup, derived now. */
    suspend fun setup(): AppControlSetup = withContext(Dispatchers.IO) {
        AppControlSetup.derive(Build.VERSION.SDK_INT, settings.canWrite(), key.exists(), records.status().failure)
    }

    /**
     * Schedules a run on Wi-Fi (research R7). While a run is going, it only marks the state
     * dirty, so the running job isn't stopped; the run schedules again when it ends.
     */
    fun schedule(reason: String) {
        Log.i(TAG, "schedule $reason")
        if (mutex.isLocked) {
            dirty = true
            return
        }
        schedule(RUN_JOB, 0L)
        scope.launch { showWaitingIfOffline() }
    }

    /** The re-sweep 10 minutes after kiosk starts (research R5, spec SC-001). */
    fun scheduleResweep() = schedule(RESWEEP_JOB, RESWEEP_DELAY_MS)

    /** The watchdog that turns Wireless debugging off 60 s after a run turned it on (research R9). */
    fun scheduleDebuggingOff() {
        val info = JobInfo.Builder(OFF_JOB, ComponentName(app, AppControlJob::class.java))
            .setMinimumLatency(OFF_DELAY_MS)
            .setOverrideDeadline(OFF_DELAY_MS + OFF_SLACK_MS)
            .setExtras(PersistableBundle().apply { putString(AppControlJob.EXTRA_KIND, AppControlJob.KIND_OFF) })
            .setPersisted(true)
            .build()
        runCatching { jobs.schedule(info) }
    }

    private fun schedule(id: Int, delayMs: Long) {
        val wifi = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            // Wireless debugging needs Wi-Fi, not the internet: offline Wi-Fi is enough.
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val info = JobInfo.Builder(id, ComponentName(app, AppControlJob::class.java))
            .setRequiredNetwork(wifi)
            .setMinimumLatency(delayMs)
            .setBackoffCriteria(BACKOFF_MS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .setExtras(PersistableBundle().apply { putString(AppControlJob.EXTRA_KIND, AppControlJob.KIND_RUN) })
            .setPersisted(true)
            .build()
        runCatching { jobs.schedule(info) }.onFailure { Log.w(TAG, "schedule failed", it) }
    }

    /** One run (from [AppControlJob]). Returns true when the job should be retried. */
    suspend fun runNow(): Boolean {
        val status = mutex.withLock {
            dirty = false
            withContext(Dispatchers.IO) { runner.run(inputs()) }
        }
        Log.i(TAG, "run done: ${status?.let { "${it.lastKind} failure=${it.failure} owed=${it.owed}" } ?: "nothing to do"}")
        if (dirty) schedule("changed during run")
        return status != null && shouldRetry(status)
    }

    private suspend fun inputs(): RunInputs {
        val config = store.config()
        val state = store.state()
        val kiosk = config.cleanPackages(self).toSet()
        val installed = gatherer.installedApps()
        val protected = ProtectedApps.of(
            ProtectedInputs(
                self = self,
                kioskPackages = kiosk,
                filePicker = controller.filePickerPackage(),
                holders = gatherer.holders(state.previousLauncher, controller.activeAdminPackages()),
                apps = installed,
            ),
        )
        return RunInputs(
            active = state.active,
            quietOtherApps = config.hardening.quietOtherApps,
            ready = setup().ready,
            installed = installed.map { it.pkg }.toSet(),
            kioskPackages = kiosk,
            protectedPackages = protected,
            self = self,
        )
    }

    /**
     * Turns Wireless debugging off if Bastion turned it on more than 45 s ago (research R9): by
     * then every run has ended, so a stored time means a crash, kill or reboot. Used by the
     * watchdog job and at every app start.
     */
    suspend fun debuggingOffIfOwed() = withContext(Dispatchers.IO) {
        val since = records.debuggingOnSince() ?: return@withContext
        if (!debuggingOffDue(since, System.currentTimeMillis())) return@withContext
        if (settings.canWrite()) settings.put(SecureSettings.ADB_WIFI_ENABLED, "0")
        records.setDebuggingOnSince(null)
        Log.i(TAG, "debugging off (watchdog)")
    }

    /**
     * 006 T036: before Bastion gives up device owner, run the restore now and wait up to
     * [timeoutMs]. Returns the packages still restricted afterwards.
     */
    suspend fun restoreForOwnerRemoval(timeoutMs: Long = OWNER_REMOVAL_WAIT_MS): List<String> {
        if (records.restricted().isNotEmpty()) {
            withTimeoutOrNull(timeoutMs) { runNow() }
        }
        return records.restricted().keys.sorted()
    }

    /** Puts the authorisation timeout back and forgets the key (research R2). */
    suspend fun forgetSetup() = withContext(Dispatchers.IO) {
        records.previousConnectionTime()?.let { saved ->
            if (settings.canWrite()) settings.put(SecureSettings.ADB_ALLOWED_CONNECTION_TIME, saved.value)
            records.setPreviousConnectionTime(null)
        }
        key.delete()
        listOf(RUN_JOB, RESWEEP_JOB).forEach { runCatching { jobs.cancel(it) } }
    }

    /** True when there is a run owed and the device isn't on Wi-Fi: show "Waiting for Wi-Fi". */
    private suspend fun showWaitingIfOffline() {
        if (onWifi() || _phase.value != RunPhase.Idle) return
        val config = store.config()
        val state = store.state()
        val quiet = state.active && config.hardening.quietOtherApps && setup().ready
        val owed = records.restricted().isNotEmpty()
        if (quiet || owed) _phase.compareAndSet(RunPhase.Idle, RunPhase.Waiting(if (quiet) RunKind.QUIET else RunKind.RESTORE))
    }

    /** Called when Wi-Fi connects: a waiting phase ends, and during kiosk a re-sweep runs (R5). */
    fun onWifiConnected() {
        val now = _phase.value
        if (now is RunPhase.Waiting) _phase.compareAndSet(now, RunPhase.Idle)
    }

    fun onWifi(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    companion object {
        private const val TAG = "Bastion.AppControl"
        const val RUN_JOB = 6001
        const val RESWEEP_JOB = 6002
        const val OFF_JOB = 6003
        const val RESWEEP_DELAY_MS = 10 * 60_000L
        const val OFF_DELAY_MS = 60_000L
        private const val OFF_SLACK_MS = 15_000L
        private const val BACKOFF_MS = 30_000L
        const val OWNER_REMOVAL_WAIT_MS = 60_000L

        /**
         * Whether a run that turned Wireless debugging on at [since] must have ended by [now]. A
         * time in the future means the clock went back, so it counts as ended (research R9).
         */
        fun debuggingOffDue(since: Long, now: Long): Boolean =
            now - since !in 0 until AppControlRunner.TIMEOUT_MS

        /**
         * Retry (T035) while a restore left restrictions owed or the run failed, except when setup
         * must be redone first. Quiet runs with some failed apps wait for the next re-sweep.
         */
        fun shouldRetry(status: StoredStatus): Boolean {
            val failure = status.failure
            if (failure != null) return !AppControlText.needsSetup(failure)
            return status.lastKind == RunKind.RESTORE && status.owed > 0
        }
    }
}
