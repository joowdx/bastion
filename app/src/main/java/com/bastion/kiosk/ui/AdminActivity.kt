package com.bastion.kiosk.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.appcontrol.AppControlSetup
import com.bastion.kiosk.appcontrol.StoredStatus
import com.bastion.kiosk.auth.AdminSession
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.config.ConfigBundle
import com.bastion.kiosk.config.ConfigCodec
import com.bastion.kiosk.config.DecodeResult
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.orOnIoError
import com.bastion.kiosk.exit.ComboKeyService
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.policy.KioskSwitch
import com.bastion.kiosk.policy.OwnerRemoval
import com.bastion.kiosk.schedule.ScheduleState
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminNav
import com.bastion.kiosk.ui.admin.AdminNavState
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.admin.AppControlUi
import com.bastion.kiosk.ui.admin.HoursUi
import com.bastion.kiosk.ui.admin.TransferMessage
import com.bastion.kiosk.ui.admin.UpdateUi
import com.bastion.kiosk.ui.admin.pages.message
import com.bastion.kiosk.ui.admin.rememberAdminNav
import com.bastion.kiosk.ui.apps.AppLabels
import com.bastion.kiosk.ui.setup.SelfProvisionActivity
import com.bastion.kiosk.ui.theme.BastionTheme
import com.bastion.kiosk.update.CheckResult
import com.bastion.kiosk.update.InstallState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Admin screen: the admin home and its category pages (005 contracts/admin-navigation.md).
 * Behind the PIN while kiosk runs (FR-017).
 */
open class AdminActivity : ComponentActivity() {
    private val app by lazy { BastionApp.from(this) }
    private var comboOn by mutableStateOf(false)
    private var notificationsUsable by mutableStateOf(true)
    private var deviceOwner by mutableStateOf(false)
    private var pendingImport by mutableStateOf<Pair<ConfigBundle, ImportPreview>?>(null)
    private var appSetup by mutableStateOf(AppControlSetup.NOT_READY)
    private var failedLabels by mutableStateOf<List<String>>(emptyList())
    private var missingApps by mutableStateOf<List<String>>(emptyList())
    private var exactAlarms by mutableStateOf(true)
    private var checking by mutableStateOf(false)
    private var checkResult by mutableStateOf<String?>(null)
    private var installState by mutableStateOf<InstallState?>(null)
    /** Checks and downloads stop when the admin screen goes away (004 research R6). */
    private val updateJobs = mutableListOf<Job>()
    /** Runs between onResume and onPause: sends an idle screen back to the PIN (FR-017). */
    private var sessionWatch: Job? = null

    /** The open page, so leaving the admin area or a fresh unlock returns to the home. */
    private var nav: AdminNavState? = null
    /** The session ran out: the PIN screen comes next, and a new admin screen after it. */
    private var toPin = false
    /** Set while Bastion opens a screen of its own (file picker, Accessibility settings): keep the page. */
    private var keepPage = false

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        closeFilePicker()
        if (uri != null) export(uri) // null = picker cancelled: say nothing (US1-5)
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        closeFilePicker()
        if (uri != null) readImport(uri)
    }

    // Settings, the PIN, start, stop, import and owner removal run in the app scope: leaving or
    // rotating this screen can't drop them half done.
    private val actions = object : AdminActions {
        override fun change(transform: (KioskConfig) -> KioskConfig) {
            save {
                app.store.updateConfig(transform)
                app.controller.reapply()
            }
        }

        override fun setPin(pin: String) {
            save { app.store.setPin(pin) }
        }

        override fun allowNotifications(openSettings: Boolean) {
            lifecycleScope.launch(app.storageErrors) {
                app.controller.allowNotifications()
                notificationsUsable = app.exitNotifier.usable()
                // The grant can't turn a blocked app or exit channel back on; the admin can.
                if (!notificationsUsable && openSettings) {
                    keepPage = true
                    runCatching {
                        startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                        )
                    }
                }
            }
        }

        override fun openAccessibility() {
            keepPage = true
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        override fun openSelfProvision() {
            keepPage = true
            startActivity(Intent(this@AdminActivity, SelfProvisionActivity::class.java))
        }

        override fun openAppControlSetup() {
            keepPage = true
            startActivity(SelfProvisionActivity.appControlIntent(this@AdminActivity))
        }

        override fun start() {
            if (switching()) return
            app.scope.launch {
                val problems = app.controller.start()
                if (problems == null) {
                    // Busy already shows progress; otherwise the new state couldn't be saved.
                    if (!switching()) toast("Kiosk didn't start. $NOT_SAVED")
                    return@launch
                }
                if (isDestroyed) return@launch
                if (problems.isEmpty()) {
                    finish()
                } else {
                    // Something changed behind the screen's back; show the live state again.
                    comboOn = ComboKeyService.isEnabled(this@AdminActivity)
                    notificationsUsable = app.exitNotifier.usable()
                    deviceOwner = app.controller.isDeviceOwner()
                }
            }
        }

        override fun stop() {
            if (switching()) return
            // App scope: a rotation during the stop must not skip the lock below. This screen
            // stays open on the admin home page (007 FR-003).
            val leave = leaveAction()
            app.scope.launch {
                app.controller.stop(leaveLockTask = leave)
                AdminSession.lock()
            }
        }

        override fun backToKiosk() {
            if (switching()) return
            KioskReturn.toKiosk(this@AdminActivity)
        }

        override fun export() = openFilePicker(Intent.ACTION_CREATE_DOCUMENT) { exportLauncher.launch(EXPORT_NAME) }
        override fun import() = openFilePicker(Intent.ACTION_OPEN_DOCUMENT) { importLauncher.launch(IMPORT_TYPES) }
        override fun confirmImport() = this@AdminActivity.confirmImport()
        override fun cancelImport() { pendingImport = null }
        override suspend fun verifyPin(pin: String) = this@AdminActivity.verifyPin(pin)
        override fun checkUpdates() = checkNow()
        override fun install() = installNow()
        override fun removeOwner() = this@AdminActivity.removeOwner()
        override fun activateKnox(key: String) = this@AdminActivity.activateKnox(key)
    }

    /** Saves in the app scope, and says so when storage refuses: the screen would just show the old value. */
    private fun save(work: suspend () -> Unit) {
        app.scope.launch {
            try {
                work()
            } catch (e: IOException) {
                Log.w(TAG, "not saved", e)
                toast(NOT_SAVED)
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch(app.storageErrors) { app.controller.rememberPreviousLauncher() }
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    val config by app.store.config.collectAsState(initial = null)
                    val state by app.store.state.collectAsState(initial = null)
                    val hasPin by app.store.hasPin.collectAsState(initial = null)
                    val knox by app.store.knoxLicense.collectAsState(initial = null)
                    val updates by app.store.updateState.collectAsState(initial = null)
                    val switching by app.controller.switching.collectAsState()
                    val runPhase by app.appControl.phase.collectAsState()
                    val runStatus by app.appControl.status.collectAsState(initial = StoredStatus())
                    val schedule by app.store.scheduleState.collectAsState(initial = ScheduleState())
                    val removingOwner by app.controller.removingOwner.collectAsState()
                    val ownerMessage by Results.owner.collectAsState()
                    val transferMessage by Results.transfer.collectAsState()
                    LaunchedEffect(runStatus) { refreshAppControl(runStatus) }
                    LaunchedEffect(config?.allowedPackages) { refreshMissingApps() }
                    // A removal started before a rotation ends here too.
                    LaunchedEffect(removingOwner) { deviceOwner = app.controller.isDeviceOwner() }
                    val navState = rememberAdminNav()
                    SideEffect { nav = navState }
                    val c = config
                    val s = state
                    val k = knox
                    val pinSet = hasPin
                    if (c != null && s != null && k != null && pinSet != null) {
                        val ui = AdminUi(
                            config = c,
                            state = s,
                            hasPin = pinSet,
                            knox = k,
                            knoxAvailable = app.knox.isAvailable(),
                            deviceOwner = deviceOwner,
                            comboOn = comboOn,
                            notificationsUsable = notificationsUsable,
                            selfPackage = packageName,
                            update = updates?.let { u -> updateUi(u) } ?: UpdateUi(),
                            transferMessage = transferMessage,
                            pendingImport = pendingImport?.second,
                            ownerMessage = ownerMessage,
                            switching = switching,
                            appControl = AppControlUi(
                                setup = appSetup,
                                phase = runPhase,
                                status = runStatus,
                                failedLabels = failedLabels,
                                removingOwner = removingOwner,
                            ),
                            hours = HoursUi(schedule, exactAlarms),
                            missingApps = missingApps,
                        )
                        AdminNav(navState, ui, actions)
                    }
                }
            }
        }
    }

    /** 006: setup readiness and the failed apps' labels, read off the main thread. */
    private suspend fun refreshAppControl(status: StoredStatus) {
        appSetup = app.appControl.setup()
        failedLabels = withContext(Dispatchers.IO) {
            status.failedApps.map { AppLabels.get(this@AdminActivity, it) }
        }
    }

    /** The chosen apps Android can't open here, read off the main thread. */
    private suspend fun refreshMissingApps() {
        val chosen = app.store.config().cleanPackages(packageName)
        missingApps = withContext(Dispatchers.IO) { chosen.filterNot(::isLaunchable) }
    }

    private fun isLaunchable(pkg: String) = packageManager.getLaunchIntentForPackage(pkg) != null

    /** True while a start or stop runs; Start, Stop and Back to kiosk do nothing then (007 FR-005). */
    private fun switching() = app.controller.switching.value != KioskSwitch.IDLE

    /**
     * How Stop kiosk leaves lock task without Android closing this screen (007 research R2).
     * Only the session admin, which sits in the kiosk home's task, has one.
     */
    protected open fun leaveAction(): (suspend () -> Unit)? = null

    /** Sends a locked admin back to the PIN while kiosk runs. */
    protected open fun openPin() {
        PinActivity.open(this)
    }

    private fun backToPin() {
        if (isFinishing) return
        toPin = true
        openPin()
        finish()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        AdminSession.touch()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Opened again by a fresh unlock: start from the home.
        nav?.reset()
    }

    override fun onResume() {
        super.onResume()
        keepPage = false
        comboOn = ComboKeyService.isEnabled(this)
        notificationsUsable = app.exitNotifier.usable()
        deviceOwner = app.controller.isDeviceOwner()
        exactAlarms = app.alarms.exact() // Alarms & reminders may have changed in Settings (009)
        // Setup may have finished in SelfProvisionActivity (006 T040).
        lifecycleScope.launch(app.storageErrors) { appSetup = app.appControl.setup() }
        lifecycleScope.launch(app.storageErrors) { refreshMissingApps() } // one may have been installed meanwhile
        lifecycleScope.launch(app.storageErrors) {
            if (app.store.state().active && !AdminSession.isUnlocked()) {
                backToPin()
                return@launch
            }
            // Automatic check: kiosk off, at most once per 24 h, fails silently (FR-009).
            if (app.updates.autoCheckDue()) updateJobs += lifecycleScope.launch(app.storageErrors) { app.updates.check(auto = true) }
        }
        sessionWatch = lifecycleScope.launch(app.storageErrors) {
            val kioskIdle = combine(app.store.state, app.controller.switching) { state, switching ->
                state.active && switching == KioskSwitch.IDLE
            }
            AdminSession.watch(kioskIdle, ::backToPin)
        }
    }

    override fun onPause() {
        super.onPause()
        sessionWatch?.cancel()
    }

    override fun onStop() {
        super.onStop()
        // A committed install carries on in Android; everything before it stops here.
        updateJobs.forEach { it.cancel() }
        updateJobs.clear()
        checking = false
        if (installState !is InstallState.Installing) installState = null
        // Leaving the admin area returns to the home next time; rotation keeps the page.
        if (!isChangingConfigurations && !keepPage) nav?.reset()
    }

    override fun onDestroy() {
        if (isFinishing && !toPin) {
            Results.owner.value = null
            Results.transfer.value = null
        }
        super.onDestroy()
    }

    // --- Export / import (002) ---

    /** Lets the system file picker run inside lock task before opening it (research R8). */
    private fun openFilePicker(action: String, launch: () -> Unit) {
        Results.transfer.value = null
        keepPage = true
        val probe = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        val picker = packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
            ?.takeIf { it != "android" } // a chooser, not the picker itself
        lifecycleScope.launch(app.storageErrors) {
            app.controller.allowFilePicker(picker)
            launch()
        }
    }

    private fun closeFilePicker() {
        app.scope.launch { app.controller.allowFilePicker(null) }
    }

    private fun export(uri: Uri) {
        // In the app scope: a session that ran out in the picker closes this screen, not the write.
        app.scope.launch {
            Results.transfer.value = try {
                val text = ConfigCodec.encode(app.store.exportBundle())
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: error("no stream")
                }
                TransferMessage("Configuration saved. The file contains the PIN hash: keep it private.")
            } catch (_: Exception) {
                TransferMessage("Export failed: the file could not be written.", isError = true)
            }
        }
    }

    private fun readImport(uri: Uri) {
        lifecycleScope.launch(app.storageErrors) {
            val bytes = try {
                withContext(Dispatchers.IO) { readLimited(uri, ConfigCodec.MAX_BYTES + 1) }
            } catch (_: Exception) {
                null
            }
            if (bytes == null) {
                Results.transfer.value = TransferMessage("Import failed: the file could not be read.", isError = true)
                return@launch
            }
            when (val result = ConfigCodec.decode(String(bytes, Charsets.UTF_8))) {
                is DecodeResult.Error -> Results.transfer.value = TransferMessage(result.message(), isError = true)
                is DecodeResult.Ok -> {
                    // Bastion itself is dropped here, as for manual choices (002 Edge Cases).
                    val config = result.bundle.config
                    val bundle = result.bundle.copy(
                        config = config.copy(allowedPackages = config.cleanPackages(packageName)),
                    )
                    pendingImport = bundle to ImportPreview.of(bundle, packageName, ::isLaunchable)
                }
            }
        }
    }

    /** Reads at most [limit] bytes so a mis-picked large file is never loaded whole (research R3). */
    private fun readLimited(uri: Uri, limit: Int): ByteArray? {
        val input = contentResolver.openInputStream(uri) ?: return null
        input.use {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (out.size() < limit) {
                val n = it.read(buf, 0, minOf(buf.size, limit - out.size()))
                if (n < 0) break
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    private fun confirmImport() {
        val (bundle, _) = pendingImport ?: return
        pendingImport = null
        app.scope.launch {
            Results.transfer.value = try {
                // Importing never starts or stops kiosk, also when the file brings kiosk hours.
                app.schedule.keepingState { app.store.importConfig(bundle.config, bundle.pin) }
                if (bundle.config.shadeExit) app.controller.allowNotifications()
                app.controller.reapply() // live session updates like a manual change (FR-011)
                notificationsUsable = app.exitNotifier.usable()
                TransferMessage("Configuration imported.")
            } catch (e: IOException) {
                Log.w(TAG, "import", e)
                TransferMessage("Import failed. $NOT_SAVED", isError = true)
            }
        }
    }

    // --- Updates and owner removal (004) ---

    /** Same check as PinActivity, sharing its attempt counter and lockout. */
    private suspend fun verifyPin(pin: String): PinGate.Result {
        val hashed = app.store.pinHash() ?: return PinGate.Result.Ok
        val correct = withContext(Dispatchers.Default) { PinHasher.verify(pin, hashed) }
        return app.pinAttempts.attempt(correct, System.currentTimeMillis())
    }

    private fun updateUi(u: com.bastion.kiosk.config.UpdateState): UpdateUi {
        val install = installState
        return UpdateUi(
            latestVersion = u.latestVersion,
            latestNotes = u.latestNotes,
            checking = checking,
            checkResult = checkResult,
            progress = when (install) {
                is InstallState.Downloading -> "Downloading… ${install.percent}%"
                InstallState.Verifying -> "Checking the download…"
                // The receiver clears pendingTo when Android refuses the session.
                InstallState.Installing -> if (u.pendingTo != null) "Installing…" else null
                is InstallState.Failed, null -> null
            },
            progressPercent = (install as? InstallState.Downloading)?.percent,
            error = (install as? InstallState.Failed)?.message ?: u.lastError,
        )
    }

    private fun checkNow() {
        checkResult = null
        if (installState is InstallState.Failed) installState = null
        checking = true
        updateJobs += lifecycleScope.launch(app.storageErrors) {
            try {
                checkResult = when (val r = app.updates.check(auto = false)) {
                    CheckResult.UpToDate -> "Bastion is up to date"
                    is CheckResult.Available -> null // the notice shows it
                    is CheckResult.Failed -> r.message
                    CheckResult.Skipped -> null
                }
            } finally {
                checking = false
            }
        }
    }

    private fun installNow() {
        checkResult = null
        installState = InstallState.Downloading(0)
        updateJobs += lifecycleScope.launch(app.storageErrors) {
            try {
                app.updates.install { s -> installState = s }
            } finally {
                if (installState !is InstallState.Installing && installState !is InstallState.Failed) installState = null
            }
        }
    }

    private fun removeOwner() {
        if (app.controller.removingOwner.value) return
        Results.owner.value = null
        app.scope.launch {
            // Restores quieted apps first, for up to 60 s (006 T036, contracts/admin-ui.md).
            val result = orOnIoError(OwnerRemoval(removed = false), TAG, "owner removal") {
                app.controller.removeDeviceOwner()
            }
            val owed = result.stillOwed.map { AppLabels.get(app, it) }
            Results.owner.value = when {
                !result.removed -> "Bastion could not remove itself as device owner."
                owed.isNotEmpty() -> "Still restricted: ${owed.joinToString(", ")}. Clear their " +
                    "background restriction in Settings › Apps."
                else -> null
            }
        }
    }

    private fun activateKnox(key: String) {
        lifecycleScope.launch(app.storageErrors) {
            app.store.setKnoxLicense(key, KnoxStatus.ACTIVATING)
            app.knox.activateLicense(key) { ok, error ->
                app.scope.launch {
                    app.store.setKnoxLicense(null, if (ok) KnoxStatus.ACTIVE else KnoxStatus.FAILED, error)
                    app.controller.reapply()
                }
            }
        }
    }

    /** Kept outside the screen: after a rotation or a new PIN entry, the next one still shows them. */
    private object Results {
        val owner = MutableStateFlow<String?>(null)
        val transfer = MutableStateFlow<TransferMessage?>(null)
    }

    companion object {
        private const val TAG = "Bastion.Admin"
        private const val NOT_SAVED = "The change could not be saved. The device's storage may be full."
        private const val EXPORT_NAME = "bastion-config.txt"
        private val IMPORT_TYPES = arrayOf("text/plain", "application/octet-stream")

        /** [unlocked] is trusted because only Bastion's own code can call this. */
        fun open(context: Context, unlocked: Boolean) {
            if (unlocked) AdminSession.unlock()
            context.startActivity(
                Intent(context, AdminActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
    }
}
