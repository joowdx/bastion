package com.bastion.kiosk.ui.setup

import com.bastion.kiosk.ui.components.BusyIndicator
import android.Manifest
import android.content.Context
import android.content.Intent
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
import com.bastion.kiosk.ui.theme.Space
import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled
import com.bastion.kiosk.ui.theme.pageTransform
import com.bastion.kiosk.ui.theme.blockWhileLeaving
import com.bastion.kiosk.ui.theme.PageMotions
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.auth.AdminSession
import com.bastion.kiosk.R
import com.bastion.kiosk.provision.PairingNotification
import com.bastion.kiosk.provision.SelfProvisionSession
import com.bastion.kiosk.provision.SettingsShortcut
import com.bastion.kiosk.provision.SetupEvent
import com.bastion.kiosk.provision.SetupFailure
import com.bastion.kiosk.provision.SetupMode
import com.bastion.kiosk.provision.SetupState
import com.bastion.kiosk.provision.SetupStep
import com.bastion.kiosk.provision.text
import com.bastion.kiosk.ui.AdminActivity
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.GroupContent
import com.bastion.kiosk.ui.components.PrimaryButton
import com.bastion.kiosk.ui.components.StatusRow
import com.bastion.kiosk.ui.components.TextAction
import com.bastion.kiosk.ui.components.TonalButton
import com.bastion.kiosk.ui.theme.BastionTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.bastion.kiosk.provision.FailureText
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.PreviewTheme
import kotlinx.coroutines.launch

/**
 * "Set up without a computer" (contracts/setup-flow-ui.md). Android 11+ only (research R8).
 * With [EXTRA_APP_CONTROL] it runs 006 "Set up app control" on a device Bastion already owns
 * (006 contracts/admin-ui.md): Prepare, Pair, Connect, Grant, Done.
 */
class SelfProvisionActivity : ComponentActivity() {

    private lateinit var session: SelfProvisionSession

    // Live Prepare checks, refreshed on resume (T028).
    private var wifi by mutableStateOf(false)
    private var developerOptions by mutableStateOf(false)
    private var wirelessDebugging by mutableStateOf<Boolean?>(null) // null while checking

    /** Set while a Settings screen opened from here is in front; that isn't leaving Bastion. */
    private var inSettings = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && PairingNotification.enabled(this)) startPairing()
            else fail(SetupFailure.NotificationsDenied)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = if (intent.getBooleanExtra(EXTRA_APP_CONTROL, false)) SetupMode.APP_CONTROL else SetupMode.OWNER
        val owner = BastionApp.from(this).controller.isDeviceOwner()
        if (Build.VERSION.SDK_INT < 30 || owner != (mode == SetupMode.APP_CONTROL)) {
            AdminActivity.open(this, unlocked = false)
            finish()
            return
        }
        session = SelfProvisionSession.open(this, mode)
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    val state by session.state.collectAsState()
                    LaunchedEffect(state.step) { onStep(state.step) }
                    Screen(state)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        inSettings = false
        if (!::session.isInitialized) return
        refreshChecks()
    }

    /** Working through the setup isn't an idle admin (001 FR-017). */
    override fun onUserInteraction() {
        super.onUserInteraction()
        AdminSession.touch()
    }

    override fun onStop() {
        super.onStop()
        // Leaving Bastion from here ends the admin session too (001 FR-017).
        if (!isChangingConfigurations && !isFinishing && !inSettings) AdminSession.lock()
    }

    override fun onDestroy() {
        // FR-011: leaving the flow closes the connection. The stored key stays (006 research R3).
        if (isFinishing && ::session.isInitialized) SelfProvisionSession.close(this)
        super.onDestroy()
    }

    private fun onStep(step: SetupStep) {
        when (step) {
            // Paired (usually from the notification): connect, check and request device owner.
            SetupStep.Connect -> session.scope.launch {
                session.provisioner.finish(session.ports.connectPort())
            }
            // The Done screen is showing; drop the connection now (T032). The stored key stays.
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
        when (session.state.value.retryStep) {
            SetupStep.Check, SetupStep.Grant -> session.scope.launch { session.provisioner.finish(null) }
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
        runCatching { startActivity(shortcut.intent(this)) }.onSuccess { inSettings = true }
    }

    private val callbacks by lazy {
        SetupCallbacks(
            onReady = ::onReady,
            onOpen = ::open,
            onRetry = ::retry,
            onCancel = ::cancel,
            onShowNotification = { PairingNotification.showPrompt(this) },
            onContinue = {
                AdminActivity.open(this, unlocked = false)
                finish()
            },
        )
    }

    @Composable
    private fun Screen(state: SetupState) {
        SetupScreen(state.step, state.failure, PrepareChecks(wifi, developerOptions, wirelessDebugging), callbacks, state.mode)
    }

    companion object {
        /** Opens the flow in app-control mode (006 "Set up app control"). */
        const val EXTRA_APP_CONTROL = "com.bastion.kiosk.extra.APP_CONTROL"

        fun appControlIntent(context: Context): Intent =
            Intent(context, SelfProvisionActivity::class.java).putExtra(EXTRA_APP_CONTROL, true)
    }
}

/** The live Prepare checks; [wirelessDebugging] is null while it is being checked. */
data class PrepareChecks(val wifi: Boolean, val developerOptions: Boolean, val wirelessDebugging: Boolean?)

/** What the setup screens can ask SelfProvisionActivity to do; each keeps its 003 behaviour. */
class SetupCallbacks(
    val onReady: () -> Unit,
    val onOpen: (SettingsShortcut) -> Unit,
    val onRetry: (SetupFailure) -> Unit,
    val onCancel: () -> Unit,
    val onShowNotification: () -> Unit,
    val onContinue: () -> Unit,
)

/**
 * One step of the flow (research R10; FR-029): the step name as the title, "Step N of 5" as the
 * status line, the step's main action in the bottom bar with Cancel beside it.
 */
@Composable
fun SetupScreen(
    step: SetupStep,
    failure: SetupFailure?,
    checks: PrepareChecks,
    on: SetupCallbacks,
    mode: SetupMode = SetupMode.OWNER,
) {
    if (step == SetupStep.Cancelled) return
    val appControl = mode == SetupMode.APP_CONTROL
    val number = SetupSteps.indexOf(step, mode)
    val failedText = failure?.text(LocalContext.current)
    BastionScaffold(
        title = when (step) {
            SetupStep.Prepare -> "Get ready"
            SetupStep.Pair -> "Pair this device"
            SetupStep.Connect -> "Connect"
            SetupStep.Check -> "Check the device"
            SetupStep.Provision -> "Become device owner"
            SetupStep.Grant -> "Allow app control"
            SetupStep.Done -> if (appControl) "App control is set up" else "Bastion is set up"
            SetupStep.Failed -> failedText?.title ?: "Setup stopped"
            SetupStep.Cancelled -> ""
        },
        status = number?.let { "Step $it of ${SetupSteps.total(mode)}" },
        statusColor = MaterialTheme.colorScheme.onSurfaceVariant,
        leading = when (step) {
            SetupStep.Done -> ({ EndIcon(R.drawable.ic_done, MaterialTheme.colorScheme.primary) })
            SetupStep.Failed -> ({ EndIcon(R.drawable.ic_failed, MaterialTheme.colorScheme.error) })
            else -> null
        },
        bottomBar = { BottomActions(step, failure, checks.wifi, on) },
    ) {
        // 010 research R8: only the body moves; the bar and buttons change in place.
        val animationsOn = rememberAnimationsEnabled()
        val direction = LocalLayoutDirection.current
        AnimatedContent(
            targetState = step,
            transitionSpec = { pageTransform(PageMotions.setup(initialState, targetState, animationsOn), direction) },
            label = "setup step",
        ) { shownStep ->
            Column(
                Modifier.fillMaxWidth().blockWhileLeaving(this),
                verticalArrangement = Arrangement.spacedBy(Space.groupGap),
            ) {
                when (shownStep) {
                    SetupStep.Prepare -> Prepare(checks, on, appControl)
                    SetupStep.Pair -> Pairing(on)
                    SetupStep.Connect -> Progress("Connecting to this device…")
                    SetupStep.Check -> Progress("Checking the device…")
                    SetupStep.Provision -> Progress("Becoming device owner…")
                    SetupStep.Grant -> Progress(
                        "Allowing app control…",
                        "Bastion turns off the 7-day debugging authorisation timeout so it doesn't need setting up again.",
                    )
                    SetupStep.Done -> Done(appControl)
                    SetupStep.Failed -> failedText?.let { Failed(it, on) }
                    SetupStep.Cancelled -> Unit
                }
            }
        }
    }
}

@Composable
private fun EndIcon(icon: Int, tint: Color) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(48.dp).padding(bottom = 8.dp))
}

@Composable
private fun BottomActions(step: SetupStep, failure: SetupFailure?, wifi: Boolean, on: SetupCallbacks) {
    val primary: Pair<String, () -> Unit>? = when (step) {
        SetupStep.Prepare -> "I'm ready" to on.onReady
        SetupStep.Pair -> "Open Developer options" to { on.onOpen(SettingsShortcut.Developer) }
        SetupStep.Done -> "Continue" to on.onContinue
        SetupStep.Failed -> failure?.let { f -> "Try again" to { on.onRetry(f) } }
        else -> null
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (step != SetupStep.Done) TextAction("Cancel", on.onCancel)
        primary?.let { (label, action) ->
            PrimaryButton(label, action, Modifier.weight(1f), enabled = step != SetupStep.Prepare || wifi)
        }
    }
}

@Composable
private fun Prepare(checks: PrepareChecks, on: SetupCallbacks, appControl: Boolean = false) {
    val (wifi, developerOptions, wirelessDebugging) = checks
    Text(
        if (appControl) {
            "Bastion will use this device's own Wireless debugging once, to allow it to quiet other " +
                "apps and turn off animations during kiosk."
        } else {
            "Bastion will turn on device owner using this device's own Wireless debugging."
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    Group(
        header = "Before you start",
        footer = if (appControl) {
            "If Android asks \"Allow wireless debugging on this network?\", tick \"Always allow on this " +
                "network\" and choose Allow. Bastion needs it on this network later."
        } else {
            "If Android asks \"Allow wireless debugging on this network?\", choose Allow."
        },
    ) {
        if (!appControl) {
            StatusRow(
                title = "Remove all accounts first",
                summary = "Bastion can't see them yet. It checks when it connects.",
                done = null,
                actionLabel = "Accounts",
                onAction = { on.onOpen(SettingsShortcut.Accounts) },
            )
        }
        StatusRow(
            title = if (wifi) "Wi-Fi connected" else "Connect to Wi-Fi",
            done = wifi,
            actionLabel = if (wifi) null else "Wi-Fi",
            onAction = { on.onOpen(SettingsShortcut.Wifi) },
        )
        StatusRow(
            title = if (developerOptions) "Developer options on" else "Turn on Developer options",
            summary = if (developerOptions) null else "Settings → About → tap Build number 7 times",
            done = developerOptions,
            actionLabel = if (developerOptions) null else "Settings",
            onAction = { on.onOpen(SettingsShortcut.Settings) },
        )
        StatusRow(
            title = when (wirelessDebugging) {
                true -> "Wireless debugging on"
                false -> "Turn on Wireless debugging"
                null -> "Checking Wireless debugging…"
            },
            summary = if (wirelessDebugging == false) "Developer options → Wireless debugging" else null,
            done = wirelessDebugging == true,
            actionLabel = if (wirelessDebugging == false && developerOptions) "Developer options" else null,
            onAction = { on.onOpen(SettingsShortcut.Developer) },
        )
    }
}

@Composable
private fun Pairing(on: SetupCallbacks) {
    Group {
        GroupContent {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PairLine(1, "Tap Open Developer options, then Wireless debugging")
                PairLine(2, "Tap Pair device with pairing code")
                PairLine(3, "Pull down Bastion's notification and type the six-digit code") {
                    TonalButton("Show notification", on.onShowNotification, Modifier.padding(top = 8.dp))
                }
                PairLine(4, "Keep the pairing dialog open until the notification says Paired")
            }
        }
    }
}

/** One numbered instruction, read as one item; [below] lines up with its text. */
@Composable
private fun PairLine(number: Int, text: String, below: @Composable () -> Unit = {}) {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val color = MaterialTheme.colorScheme.onSurface
        Text("$number.", style = MaterialTheme.typography.bodyLarge, color = color)
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = color)
            below()
        }
    }
}

@Composable
private fun Progress(label: String, note: String? = null) {
    Group {
        GroupContent {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                BusyIndicator(label)
                note?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Done(appControl: Boolean = false) {
    Group {
        GroupContent {
            Column {
                Text(
                    if (appControl) "Bastion can now control other apps." else "Bastion is now the device owner.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    if (appControl) {
                        "Wireless debugging is back to how it was. Turn on Quiet other apps or Turn off " +
                            "animations on the Hardening page."
                    } else {
                        "Wireless debugging is back to how it was before setup. You can add your accounts back."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Failed(text: FailureText, on: SetupCallbacks) {
    Group {
        GroupContent {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(text.body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                text.shortcut?.let { shortcut ->
                    TonalButton(shortcutLabel(shortcut), { on.onOpen(shortcut) }, Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

private fun shortcutLabel(shortcut: SettingsShortcut) = when (shortcut) {
    SettingsShortcut.Accounts -> "Open Accounts"
    SettingsShortcut.Wifi -> "Open Wi-Fi settings"
    SettingsShortcut.Developer -> "Open Developer options"
    SettingsShortcut.Notifications -> "Open notification settings"
    SettingsShortcut.Settings -> "Open Settings"
}

private val previewCallbacks = SetupCallbacks({}, {}, {}, {}, {}, {})
private val previewChecks = PrepareChecks(wifi = true, developerOptions = true, wirelessDebugging = false)

@Composable
private fun SetupPreview(
    dark: Boolean,
    step: SetupStep,
    failure: SetupFailure? = null,
    mode: SetupMode = SetupMode.OWNER,
) = PreviewTheme(dark) { SetupScreen(step, failure, previewChecks, previewCallbacks, mode) }

@DarkPreviews @Composable private fun AppControlPrepareDark() = SetupPreview(true, SetupStep.Prepare, mode = SetupMode.APP_CONTROL)
@LightPreview @Composable private fun AppControlGrantLight() = SetupPreview(false, SetupStep.Grant, mode = SetupMode.APP_CONTROL)
@DarkPreviews @Composable private fun AppControlGrantDark() = SetupPreview(true, SetupStep.Grant, mode = SetupMode.APP_CONTROL)
@LightPreview @Composable private fun AppControlDoneLight() = SetupPreview(false, SetupStep.Done, mode = SetupMode.APP_CONTROL)

@DarkPreviews @Composable private fun PrepareDark() = SetupPreview(true, SetupStep.Prepare)
@LightPreview @Composable private fun PrepareLight() = SetupPreview(false, SetupStep.Prepare)
@DarkPreviews @Composable private fun PairDark() = SetupPreview(true, SetupStep.Pair)
@LightPreview @Composable private fun PairLight() = SetupPreview(false, SetupStep.Pair)
@DarkPreviews @Composable private fun ConnectDark() = SetupPreview(true, SetupStep.Connect)
@LightPreview @Composable private fun ConnectLight() = SetupPreview(false, SetupStep.Connect)
@DarkPreviews @Composable private fun CheckDark() = SetupPreview(true, SetupStep.Check)
@LightPreview @Composable private fun CheckLight() = SetupPreview(false, SetupStep.Check)
@DarkPreviews @Composable private fun ProvisionDark() = SetupPreview(true, SetupStep.Provision)
@LightPreview @Composable private fun ProvisionLight() = SetupPreview(false, SetupStep.Provision)
@DarkPreviews @Composable private fun DoneDark() = SetupPreview(true, SetupStep.Done)
@LightPreview @Composable private fun DoneLight() = SetupPreview(false, SetupStep.Done)
@DarkPreviews @Composable private fun FailedDark() = SetupPreview(true, SetupStep.Failed, SetupFailure.NoWifi)
@LightPreview @Composable private fun FailedLight() = SetupPreview(false, SetupStep.Failed, SetupFailure.NoWifi)
