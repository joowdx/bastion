package com.bastion.kiosk.ui.setup

import android.Manifest
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.provision.PairingNotification
import com.bastion.kiosk.provision.SelfProvisionSession
import com.bastion.kiosk.provision.SettingsShortcut
import com.bastion.kiosk.provision.SetupEvent
import com.bastion.kiosk.provision.SetupFailure
import com.bastion.kiosk.provision.SetupState
import com.bastion.kiosk.provision.SetupStep
import com.bastion.kiosk.provision.text
import com.bastion.kiosk.ui.AdminActivity
import com.bastion.kiosk.ui.theme.BastionTheme
import kotlinx.coroutines.launch

/** "Set up without a computer" (contracts/setup-flow-ui.md). Android 11+ only (research R8). */
class SelfProvisionActivity : ComponentActivity() {

    private lateinit var session: SelfProvisionSession

    // Live Prepare checks, refreshed on resume (T028).
    private var wifi by mutableStateOf(false)
    private var developerOptions by mutableStateOf(false)
    private var wirelessDebugging by mutableStateOf<Boolean?>(null) // null while checking

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && PairingNotification.enabled(this)) startPairing()
            else fail(SetupFailure.NotificationsDenied)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < 30 || BastionApp.from(this).controller.isDeviceOwner()) {
            AdminActivity.open(this, unlocked = false)
            finish()
            return
        }
        session = SelfProvisionSession.open(this)
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    val state by session.state.collectAsState()
                    LaunchedEffect(state.step) { onStep(state.step) }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Set up without a computer", style = MaterialTheme.typography.headlineSmall)
                        Content(state)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::session.isInitialized) return
        refreshChecks()
    }

    override fun onDestroy() {
        // FR-011: leaving the flow closes the connection and forgets the key.
        if (isFinishing && ::session.isInitialized) SelfProvisionSession.close(this)
        super.onDestroy()
    }

    private fun onStep(step: SetupStep) {
        when (step) {
            // Paired (usually from the notification): connect, check and request device owner.
            SetupStep.Connect -> session.scope.launch {
                session.provisioner.finish(session.ports.connectPort())
            }
            // The Done screen is showing; drop the connection and key now (T032).
            SetupStep.Done -> SelfProvisionSession.close(this)
            SetupStep.Cancelled -> finish()
            else -> Unit
        }
    }

    private fun refreshChecks() {
        wifi = onWifi()
        developerOptions =
            Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val step = session.state.value.step
        if (!wifi && (step == SetupStep.Prepare || step == SetupStep.Pair)) {
            if (step == SetupStep.Pair) fail(SetupFailure.NoWifi)
            wirelessDebugging = false
            return
        }
        if (step == SetupStep.Prepare) {
            wirelessDebugging = null
            lifecycleScope.launch { wirelessDebugging = session.ports.connectPort() != null }
        }
    }

    private fun onWifi(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private fun fail(failure: SetupFailure) = session.provisioner.dispatch(SetupEvent.Fail(failure))

    private fun onReady() {
        if (!onWifi()) return fail(SetupFailure.NoWifi)
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        when {
            needsPermission -> notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            !PairingNotification.enabled(this) -> fail(SetupFailure.NotificationsDenied)
            else -> startPairing()
        }
    }

    private fun startPairing() {
        session.provisioner.dispatch(SetupEvent.Ready)
        PairingNotification.showPrompt(this)
    }

    private fun retry(failure: SetupFailure) {
        when (failure.retryFrom) {
            SetupStep.Check -> session.scope.launch { session.provisioner.finish(null) }
            SetupStep.Pair -> {
                session.provisioner.dispatch(SetupEvent.Retry)
                PairingNotification.showPrompt(this)
            }
            else -> {
                session.provisioner.dispatch(SetupEvent.Retry)
                refreshChecks()
            }
        }
    }

    private fun cancel() {
        SelfProvisionSession.close(this)
        finish()
    }

    private fun open(shortcut: SettingsShortcut) {
        runCatching { startActivity(shortcut.intent(this)) }
    }

    @Composable
    private fun Content(state: SetupState) {
        when (state.step) {
            SetupStep.Prepare -> Prepare()
            SetupStep.Pair -> Pairing()
            SetupStep.Connect -> Progress("Connecting to this device…")
            SetupStep.Check -> Progress("Checking the device…")
            SetupStep.Provision -> Progress("Becoming device owner…")
            SetupStep.Done -> Done()
            SetupStep.Failed -> state.failure?.let { Failed(it) }
            SetupStep.Cancelled -> Unit
        }
    }

    @Composable
    private fun Prepare() {
        Text("Bastion will turn on device owner using this device's own Wireless debugging.")
        Item(null, "No accounts on the device (Bastion checks this when it connects)") {
            OutlinedButton(onClick = { open(SettingsShortcut.Accounts) }) { Text("Accounts") }
        }
        Item(wifi, if (wifi) "Wi-Fi connected" else "Connect to Wi-Fi") {
            if (!wifi) OutlinedButton(onClick = { open(SettingsShortcut.Wifi) }) { Text("Wi-Fi") }
        }
        Item(
            developerOptions,
            if (developerOptions) "Developer options on"
            else "Turn on Developer options: Settings → About → tap Build number 7 times",
        ) {
            if (!developerOptions) OutlinedButton(onClick = { open(SettingsShortcut.Settings) }) { Text("Settings") }
        }
        Item(
            wirelessDebugging,
            when (wirelessDebugging) {
                true -> "Wireless debugging on"
                false -> "Turn on Developer options → Wireless debugging"
                null -> "Checking Wireless debugging…"
            },
        ) {
            if (wirelessDebugging == false && developerOptions) {
                OutlinedButton(onClick = { open(SettingsShortcut.Developer) }) { Text("Developer options") }
            }
        }
        Text(
            "If Android asks \"Allow wireless debugging on this network?\", choose Allow.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = ::onReady, enabled = wifi) { Text("I'm ready") }
            TextButton(onClick = ::cancel) { Text("Cancel") }
        }
    }

    @Composable
    private fun Pairing() {
        Text(
            "Open Wireless debugging → Pair device with pairing code. Then pull down the " +
                "notification and type the six-digit code there. Don't close the pairing dialog.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { open(SettingsShortcut.Developer) }) { Text("Open Developer options") }
            OutlinedButton(onClick = { PairingNotification.showPrompt(this@SelfProvisionActivity) }) {
                Text("Show notification")
            }
        }
        TextButton(onClick = ::cancel) { Text("Cancel") }
    }

    @Composable
    private fun Progress(label: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Spacer(Modifier.width(16.dp))
            Text(label)
        }
        TextButton(onClick = ::cancel) { Text("Cancel") }
    }

    @Composable
    private fun Done() {
        Text("Bastion is now the device owner.", style = MaterialTheme.typography.titleMedium)
        Text("You can turn off Wireless debugging and add your accounts back.")
        Button(onClick = {
            AdminActivity.open(this@SelfProvisionActivity, unlocked = false)
            finish()
        }) { Text("Continue") }
    }

    @Composable
    private fun Failed(failure: SetupFailure) {
        val text = failure.text(this)
        Text(text.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        Text(text.body)
        text.shortcut?.let { shortcut ->
            OutlinedButton(onClick = { open(shortcut) }) { Text(shortcutLabel(shortcut)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { retry(failure) }) { Text("Try again") }
            TextButton(onClick = ::cancel) { Text("Cancel") }
        }
    }

    private fun shortcutLabel(shortcut: SettingsShortcut) = when (shortcut) {
        SettingsShortcut.Accounts -> "Open Accounts"
        SettingsShortcut.Wifi -> "Open Wi-Fi settings"
        SettingsShortcut.Developer -> "Open Developer options"
        SettingsShortcut.Notifications -> "Open notification settings"
        SettingsShortcut.Settings -> "Open Settings"
    }

    /** One checklist row; [done] null means a reminder or a check still running. */
    @Composable
    private fun Item(done: Boolean?, label: String, action: @Composable () -> Unit = {}) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (done) { true -> "✓"; false -> "•"; null -> "○" },
                color = when (done) {
                    true -> MaterialTheme.colorScheme.primary
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.width(12.dp))
            Text(label, Modifier.weight(1f))
            action()
        }
    }
}
