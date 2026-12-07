package com.bastion.kiosk.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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
import com.bastion.kiosk.exit.ComboKeyService
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.policy.KioskSwitch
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Admin screen: the admin home and its category pages (005 contracts/admin-navigation.md).
 * Behind the PIN while kiosk runs (FR-017).
 */
open class AdminActivity : ComponentActivity() {
    private val app by lazy { BastionApp.from(this) }
    private var comboOn by mutableStateOf(false)
    private var notificationsUsable by mutableStateOf(true)
    private var deviceOwner by mutableStateOf(false)
    private var transferMessage by mutableStateOf<TransferMessage?>(null)
    private var pendingImport by mutableStateOf<Pair<ConfigBundle, ImportPreview>?>(null)
    private var ownerMessage by mutableStateOf<String?>(null)
    private var appSetup by mutableStateOf(AppControlSetup.NOT_READY)
    private var failedLabels by mutableStateOf<List<String>>(emptyList())
    private var removingOwner by mutableStateOf(false)
    private var exactAlarms by mutableStateOf(true)
    private var checking by mutableStateOf(false)
    private var checkResult by mutableStateOf<String?>(null)
    private var installState by mutableStateOf<InstallState?>(null)
    /** Checks and downloads stop when the admin screen goes away (004 research R6). */
    private val updateJobs = mutableListOf<Job>()

    /** The open page, so leaving the admin area or a fresh unlock returns to the home. */
    private var nav: AdminNavState? = null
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

    private val actions = object : AdminActions {
        override fun change(transform: (KioskConfig) -> KioskConfig) {
            lifecycleScope.launch {
                app.store.updateConfig(transform)
                app.controller.reapply()
            }
        }

        override fun setPin(pin: String) {
            lifecycleScope.launch { app.store.setPin(pin) }
        }

        override fun allowNotifications(openSettings: Boolean) {
            lifecycleScope.launch {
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
            lifecycleScope.launch {
                val problems = app.controller.start() ?: return@launch // busy: already showing progress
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
            AdminSession.lock()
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { app.controller.rememberPreviousLauncher() }
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    val config by app.store.config.collectAsState(initial = null)
                    val state by app.store.state.collectAsState(initial = null)
                    val hasPin by app.store.hasPin.collectAsState(initial = false)
                    val knox by app.store.knoxLicense.collectAsState(initial = null)
                    val updates by app.store.updateState.collectAsState(initial = null)
                    val switching by app.controller.switching.collectAsState()
                    val runPhase by app.appControl.phase.collectAsState()
                    val runStatus by app.appControl.status.collectAsState(initial = StoredStatus())
                    val schedule by app.store.scheduleState.collectAsState(initial = ScheduleState())
                    LaunchedEffect(runStatus) { refreshAppControl(runStatus) }
                    val navState = rememberAdminNav()
                    SideEffect { nav = navState }
                    val c = config
                    val s = state
                    val k = knox
                    if (c != null && s != null && k != null) {
                        val ui = AdminUi(
                            config = c,
                            state = s,
                            hasPin = hasPin,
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
        lifecycleScope.launch { appSetup = app.appControl.setup() }
        lifecycleScope.launch {
            if (app.store.state().active && !AdminSession.isUnlocked()) {
                openPin()
                finish()
                return@launch
            }
            // Automatic check: kiosk off, at most once per 24 h, fails silently (FR-009).
            if (app.updates.autoCheckDue()) updateJobs += lifecycleScope.launch { app.updates.check(auto = true) }
        }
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

    // --- Export / import (002) ---

    /** Lets the system file picker run inside lock task before opening it (research R8). */
    private fun openFilePicker(action: String, launch: () -> Unit) {
        transferMessage = null
        keepPage = true
        val probe = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        val picker = packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
            ?.takeIf { it != "android" } // a chooser, not the picker itself
        lifecycleScope.launch {
            app.controller.allowFilePicker(picker)
            launch()
        }
    }

    private fun closeFilePicker() {
        app.scope.launch { app.controller.allowFilePicker(null) }
    }

    private fun export(uri: Uri) {
        lifecycleScope.launch {
            transferMessage = try {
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
        lifecycleScope.launch {
            val bytes = try {
                withContext(Dispatchers.IO) { readLimited(uri, ConfigCodec.MAX_BYTES + 1) }
            } catch (_: Exception) {
                null
            }
            if (bytes == null) {
                transferMessage = TransferMessage("Import failed: the file could not be read.", isError = true)
                return@launch
            }
            when (val result = ConfigCodec.decode(String(bytes, Charsets.UTF_8))) {
                is DecodeResult.Error -> transferMessage = TransferMessage(result.message(), isError = true)
                is DecodeResult.Ok -> {
                    val preview = ImportPreview.of(result.bundle, packageName) {
                        packageManager.getLaunchIntentForPackage(it) != null
                    }
                    pendingImport = result.bundle to preview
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
        lifecycleScope.launch {
            app.store.importConfig(bundle.config, bundle.pin)
            app.controller.reapply() // live session updates like a manual change (FR-011)
            transferMessage = TransferMessage("Configuration imported.")
        }
    }

    // --- Updates and owner removal (004) ---

    /** Same check as PinActivity, sharing its attempt counter and lockout. */
    private suspend fun verifyPin(pin: String): PinGate.Result {
        val hashed = app.store.pinHash() ?: return PinGate.Result.Ok
        val correct = withContext(Dispatchers.Default) { PinHasher.verify(pin, hashed) }
        val (result, next) = PinGate.attempt(app.store.attempts(), correct, System.currentTimeMillis())
        app.store.setAttempts(next)
        return result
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
        updateJobs += lifecycleScope.launch {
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
        updateJobs += lifecycleScope.launch {
            try {
                app.updates.install { s -> installState = s }
            } finally {
                if (installState !is InstallState.Installing && installState !is InstallState.Failed) installState = null
            }
        }
    }

    private fun removeOwner() {
        ownerMessage = null
        lifecycleScope.launch {
            // Restores quieted apps first, for up to 60 s (006 T036, contracts/admin-ui.md).
            removingOwner = true
            val result = try {
                app.controller.removeDeviceOwner()
            } finally {
                removingOwner = false
            }
            deviceOwner = app.controller.isDeviceOwner()
            val owed = result.stillOwed.map { AppLabels.get(this@AdminActivity, it) }
            ownerMessage = when {
                !result.removed -> "Bastion could not remove itself as device owner."
                owed.isNotEmpty() -> "Still restricted: ${owed.joinToString(", ")}. Clear their " +
                    "background restriction in Settings › Apps."
                else -> null
            }
        }
    }

    private fun activateKnox(key: String) {
        lifecycleScope.launch {
            app.store.setKnoxLicense(key, KnoxStatus.ACTIVATING)
            app.knox.activateLicense(key) { ok, error ->
                app.scope.launch {
                    app.store.setKnoxLicense(null, if (ok) KnoxStatus.ACTIVE else KnoxStatus.FAILED, error)
                    app.controller.reapply()
                }
            }
        }
    }

    companion object {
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
