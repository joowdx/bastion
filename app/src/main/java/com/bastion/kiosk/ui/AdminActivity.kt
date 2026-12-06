package com.bastion.kiosk.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.auth.AdminSession
import com.bastion.kiosk.config.ConfigBundle
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinHasher
import com.bastion.kiosk.config.ConfigCodec
import com.bastion.kiosk.config.DecodeResult
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.config.KioskState
import com.bastion.kiosk.config.KnoxLicense
import com.bastion.kiosk.exit.ComboKeyService
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.ui.settings.KnoxSection
import com.bastion.kiosk.ui.settings.SettingsScreen
import com.bastion.kiosk.ui.settings.TransferMessage
import com.bastion.kiosk.ui.settings.TransferSection
import com.bastion.kiosk.ui.settings.UpdateSection
import com.bastion.kiosk.ui.settings.UpdateUi
import com.bastion.kiosk.update.CheckResult
import com.bastion.kiosk.update.InstallState
import kotlinx.coroutines.Job
import com.bastion.kiosk.ui.settings.message
import com.bastion.kiosk.ui.setup.NotDeviceOwnerCard
import com.bastion.kiosk.ui.setup.SetupChecklist
import com.bastion.kiosk.ui.theme.BastionTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Admin screen: status, setup, start/stop and settings. Behind the PIN while kiosk runs (FR-017). */
class AdminActivity : ComponentActivity() {
    private val app by lazy { BastionApp.from(this) }
    private var comboOn by mutableStateOf(false)
    private var deviceOwner by mutableStateOf(false)
    private var transferMessage by mutableStateOf<TransferMessage?>(null)
    private var pendingImport by mutableStateOf<Pair<ConfigBundle, ImportPreview>?>(null)
    private var ownerMessage by mutableStateOf<String?>(null)
    private var checking by mutableStateOf(false)
    private var checkResult by mutableStateOf<String?>(null)
    private var installState by mutableStateOf<InstallState?>(null)
    /** Checks and downloads stop when the admin screen goes away (004 research R6). */
    private val updateJobs = mutableListOf<Job>()

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        closeFilePicker()
        if (uri != null) export(uri) // null = picker cancelled: say nothing (US1-5)
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        closeFilePicker()
        if (uri != null) readImport(uri)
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
                    val c = config
                    val s = state
                    val k = knox
                    if (c != null && s != null && k != null) {
                        AdminContent(c, s, hasPin, k, updates?.let { u -> updateUi(u) } ?: UpdateUi())
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        comboOn = ComboKeyService.isEnabled(this)
        deviceOwner = app.controller.isDeviceOwner()
        lifecycleScope.launch {
            if (app.store.state().active && !AdminSession.isUnlocked()) {
                PinActivity.open(this@AdminActivity)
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
    }

    @Composable
    private fun AdminContent(config: KioskConfig, state: KioskState, hasPin: Boolean, knox: KnoxLicense, update: UpdateUi) {
        val scope = rememberCoroutineScope()
        var problems by remember { mutableStateOf<List<StartProblem>>(emptyList()) }
        val change: ((KioskConfig) -> KioskConfig) -> Unit = { t ->
            scope.launch {
                app.store.updateConfig(t)
                app.controller.reapply()
            }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text("Bastion", style = MaterialTheme.typography.headlineMedium)
            Text(
                if (state.active) "Kiosk is running" else "Kiosk is off",
                color = if (state.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!deviceOwner) NotDeviceOwnerCard()

            SetupChecklist(
                hasPin = hasPin,
                hasApps = config.hasRequiredApps(packageName),
                comboNeeded = config.mode == KioskMode.SINGLE_APP,
                comboOn = comboOn,
                onSetPin = { pin -> scope.launch { app.store.setPin(pin) } },
                onOpenAccessibility = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
            )

            Spacer(Modifier.height(16.dp))
            Row {
                if (state.active) {
                    Button(
                        onClick = {
                            scope.launch {
                                app.controller.stop()
                                AdminSession.lock()
                                // Emptying the lock task allowlist makes Android close every task
                                // that was locked, this screen included. Open it again.
                                reopenedAt = SystemClock.elapsedRealtime()
                                open(applicationContext, unlocked = false)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("Stop kiosk") }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = { AdminSession.lock(); finish() }) { Text("Back to kiosk") }
                } else if (deviceOwner) {
                    Button(onClick = {
                        scope.launch {
                            problems = app.controller.start()
                            if (problems.isEmpty()) finish()
                        }
                    }) { Text("Start kiosk") }
                }
            }
            problems.forEach { Text(it.message(), color = MaterialTheme.colorScheme.error) }

            TransferSection(
                knox = app.knox.isAvailable(),
                message = transferMessage,
                preview = pendingImport?.second,
                onExport = { openFilePicker(Intent.ACTION_CREATE_DOCUMENT) { exportLauncher.launch(EXPORT_NAME) } },
                onImport = { openFilePicker(Intent.ACTION_OPEN_DOCUMENT) { importLauncher.launch(IMPORT_TYPES) } },
                onConfirmImport = { confirmImport() },
                onCancelImport = { pendingImport = null },
            )

            UpdateSection(
                kioskActive = state.active,
                deviceOwner = deviceOwner,
                hasPin = hasPin,
                update = update,
                ownerMessage = ownerMessage,
                verifyPin = { pin -> verifyPin(pin) },
                onCheck = { checkNow() },
                onInstall = { installNow() },
                onRemoveOwner = { removeOwner() },
            )

            SettingsScreen(config, change, knox = app.knox.isAvailable())
            // Only on Samsung devices with a build that includes the Knox SDK.
            if (app.knox.isAvailable()) KnoxSection(
                license = knox,
                options = config.knox,
                fullScreen = config.fullScreen,
                onActivate = { key -> activateKnox(key) },
                onChange = { o -> change { it.copy(knox = o) } },
            )
            Spacer(Modifier.height(48.dp))
        }
    }

    // --- Export / import (002) ---

    /** Lets the system file picker run inside lock task before opening it (research R8). */
    private fun openFilePicker(action: String, launch: () -> Unit) {
        transferMessage = null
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
            val removed = app.controller.removeDeviceOwner()
            deviceOwner = app.controller.isDeviceOwner()
            if (!removed) ownerMessage = "Bastion could not remove itself as device owner."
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

        @Volatile private var reopenedAt = Long.MIN_VALUE

        /**
         * True just after Stop kiosk reopened this screen. The HOME screen then stays out of the
         * way instead of opening the previous launcher on top of it.
         */
        fun reopenedAfterStop(): Boolean =
            reopenedAt != Long.MIN_VALUE && SystemClock.elapsedRealtime() - reopenedAt < REOPEN_WINDOW_MS

        private const val REOPEN_WINDOW_MS = 3_000L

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

private fun StartProblem.message() = when (this) {
    StartProblem.NOT_DEVICE_OWNER -> "Bastion must be the device owner."
    StartProblem.NO_PIN -> "Set an admin PIN first."
    StartProblem.NO_APPS -> "Choose the app(s) for kiosk mode."
    StartProblem.COMBO_SERVICE_OFF -> "Turn on the exit key combo in Accessibility settings."
}
