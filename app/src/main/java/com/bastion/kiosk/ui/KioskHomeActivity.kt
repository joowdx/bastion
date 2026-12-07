package com.bastion.kiosk.ui

import com.bastion.kiosk.ui.components.BusyIndicator
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.OnDeviceExit
import com.bastion.kiosk.policy.AppExits
import com.bastion.kiosk.policy.RelaunchTracker
import com.bastion.kiosk.ui.apps.LaunchableApp
import com.bastion.kiosk.ui.apps.loadApps
import com.bastion.kiosk.ui.components.RookMark
import com.bastion.kiosk.ui.theme.BastionShapes
import com.bastion.kiosk.ui.theme.BastionTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.ImageBitmap
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews

/**
 * Lock task root and HOME activity (R2, R4). Runs the boot decision, holds lock task, launches and
 * relaunches the pinned app, shows the multi-app grid, and forwards HOME when kiosk is off.
 * During a session the PIN and admin screens open in this activity's task (007 research R3), so
 * Bastion holds one locked task and Stop kiosk keeps the admin screen on top of this one.
 */
class KioskHomeActivity : ComponentActivity() {
    private val app by lazy { BastionApp.from(this) }
    private val tracker = RelaunchTracker()
    private val exits by lazy { AppExits(this) }
    private var config by mutableStateOf<KioskConfig?>(null)
    private val fallbackState = mutableStateOf<String?>(null)
    private var fallback: String?
        get() = fallbackState.value
        set(value) {
            fallbackState.value = value
            fallbackShowing = value != null
        }
    private var launchedPinned = false
    private var launchedAt = 0L
    private var launchedAtWall = 0L
    private var pendingLaunch: Job? = null
    /** 009 research R1: Home (allowed with the shade exit) came here; the next resume isn't an app exit. */
    private var homePressed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fallbackShowing = false
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    val c = config
                    val message = fallback
                    when {
                        c == null -> Unit
                        message != null -> FallbackScreen(
                            message = message,
                            onRetry = { retry() },
                            onAdmin = { SessionPinActivity.open(this) },
                        )
                        c.mode == KioskMode.MULTI_APP -> AppGrid(c.allowedPackages) { launch(it) }
                        else -> StartingScreen { SessionPinActivity.open(this) }
                    }
                }
            }
        }
        lifecycleScope.launch {
            app.store.config.collect {
                config = it
                applyKioskWindow(it.fullScreen, it.hardening.keepScreenOn)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePressed = true
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            app.controller.handleBootIfNeeded()
            val state = app.store.state()
            if (!state.active) {
                forwardHome(state.previousLauncher)
                return@launch
            }
            holdLockTask()
            val c = app.store.config()
            if (c.mode == KioskMode.SINGLE_APP && fallback == null) onSingleAppResume(c)
        }
    }

    override fun onPause() {
        super.onPause()
        pendingLaunch?.cancel()
    }

    private fun holdLockTask() {
        val am = getSystemService(ActivityManager::class.java)
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE &&
            dpm.isLockTaskPermitted(packageName)
        ) {
            runCatching { startLockTask() }
        }
    }

    /**
     * Pinned app came back to us: relaunch it, unless it failed too often (FR-016a). A Home press
     * relaunches it without counting as a failure (009 research R1).
     */
    private suspend fun onSingleAppResume(c: KioskConfig) {
        val home = homePressed
        homePressed = false
        val exitLost = intent.getBooleanExtra(EXTRA_EXIT_LOST, false)
        intent.removeExtra(EXTRA_EXIT_LOST)
        // 009 FR-009: the fallback only when no on-device exit is left. The flag comes from the
        // combo's unbind, when the setting may still list the service.
        val onDevice = app.controller.onDeviceExits(c).let { if (exitLost) it - OnDeviceExit.COMBO else it }
        if (onDevice.isEmpty()) {
            fallback = lostExitMessage(shadeExitOn = c.shadeExit)
            return
        }
        val pkg = c.cleanPackages(packageName).firstOrNull() ?: run {
            fallback = "No app is pinned. Open the admin screen to choose one."
            return
        }
        val endedAt = SystemClock.elapsedRealtime()
        pendingLaunch?.cancel()
        pendingLaunch = lifecycleScope.launch {
            if (launchedPinned && !home) {
                // The delay also gives Android time to write the crash record.
                delay(RELAUNCH_DELAY_MS)
                val crashed = withContext(Dispatchers.IO) { exits.crashedSince(pkg, launchedAtWall) }
                if (!tracker.onAppEnded(endedAt, launchedAt, crashed)) {
                    fallback = "The app stopped several times in a row."
                    return@launch
                }
            }
            if (!launchPinned(pkg)) fallback = "The pinned app is not installed."
        }
    }

    /**
     * Starts the pinned app in its own locked task and drops Bastion's lock first, so the app's
     * task is the root locked task. Android never finishes or backgrounds that task's first screen,
     * so Back there does nothing instead of closing the app. If the locked start is refused, falls
     * back to a plain start under Bastion's own lock (Back then closes the app and it relaunches).
     */
    private fun launchPinned(pkg: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        val options = ActivityOptions.makeBasic().setLockTaskEnabled(true).toBundle()
        runCatching { stopLockTask() }
        return runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options) }
            .onSuccess { markLaunched() }
            .isSuccess || run {
                holdLockTask()
                launch(pkg)
            }
    }

    private fun retry() {
        tracker.reset()
        launchedPinned = false
        fallback = null
        lifecycleScope.launch { config?.let { onSingleAppResume(it) } }
    }

    private fun launch(pkg: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching { startActivity(intent) }
            .onSuccess { markLaunched() }
            .isSuccess
    }

    private fun markLaunched() {
        launchedPinned = true
        launchedAt = SystemClock.elapsedRealtime()
        launchedAtWall = System.currentTimeMillis()
    }

    /** Kiosk off: behave as a pass-through HOME (R4). */
    private fun forwardHome(previous: String?) {
        val target = previous?.let { ComponentName.unflattenFromString(it) }
        val intent = if (target != null) {
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(target)
        } else {
            Intent(this, AdminActivity::class.java)
        }
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { startActivity(Intent(this, AdminActivity::class.java)) }
        finish()
    }

    companion object {
        private const val RELAUNCH_DELAY_MS = 500L
        private const val CORNER_TAPS = "Tap the top-left corner 5 times to open the admin PIN."

        /** Says which on-device exit stopped and names the corner taps on this screen (009 FR-009). */
        private fun lostExitMessage(shadeExitOn: Boolean): String =
            if (shadeExitOn) {
                "Exit from the notification shade stopped working. $CORNER_TAPS"
            } else {
                "The exit key combo stopped working. $CORNER_TAPS"
            }

        private const val EXTRA_EXIT_LOST = "exit_lost"

        /** True while the fallback screen shows; [KioskReturn] then just finishes the session screen. */
        @Volatile var fallbackShowing = false
            private set

        /** [exitLost]: the last on-device exit stopped working (001 FR-008b, 009 FR-009). */
        fun open(context: Context, exitLost: Boolean = false) {
            context.startActivity(
                Intent(context, KioskHomeActivity::class.java)
                    .putExtra(EXTRA_EXIT_LOST, exitLost)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
    }
}

/** Shown while the boot decision runs: the brand mark over a busy mark (FR-024; 008 FR-008). */
@Composable
private fun StartingScreen(onAdmin: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.align(Alignment.Center).width(160.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RookMark(size = 72.dp, contentDescription = "Bastion is starting")
            BusyIndicator("Starting…", Modifier.padding(top = 24.dp))
        }
        CornerTaps(Modifier.align(Alignment.TopStart), onTriggered = onAdmin)
    }
}

/**
 * The multi-app grid (research R10; FR-023): neutral, no title or brand mark. The top-left
 * corner stays clear for [CornerTaps] (FR-026).
 */
@Composable
private fun AppGrid(packages: List<String>, onLaunch: (String) -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<LaunchableApp>?>(null, packages) {
        value = withContext(Dispatchers.IO) { loadApps(context, packages) }
    }
    AppGridContent(apps, onLaunch) { SessionPinActivity.open(context) }
}

@Composable
private fun AppGridContent(apps: List<LaunchableApp>?, onLaunch: (String) -> Unit, onAdmin: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val list = apps
        if (list == null) {
            BusyIndicator("Loading apps…", Modifier.align(Alignment.Center), size = 32.dp)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(128.dp),
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 96.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(list, key = { it.packageName }) { a ->
                    Column(
                        Modifier
                            .clip(BastionShapes.Container)
                            .clickable(onClickLabel = "Open") { onLaunch(a.packageName) }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(a.icon, contentDescription = null, Modifier.size(72.dp))
                        Text(
                            a.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
        }
        CornerTaps(Modifier.align(Alignment.TopStart), onTriggered = onAdmin)
    }
}

private fun previewApps() = listOf("Menu", "Payments", "Loyalty card", "A very long app name that wraps").mapIndexed { i, label ->
    LaunchableApp("com.example.app$i", label, ImageBitmap(72, 72))
}

@DarkPreviews @Composable
private fun GridDark() = PreviewTheme(true) { AppGridContent(previewApps(), {}, {}) }

@LightPreview @Composable
private fun GridLight() = PreviewTheme(false) { AppGridContent(previewApps(), {}, {}) }

@DarkPreviews @Composable
private fun StartingDark() = PreviewTheme(true) { StartingScreen {} }

@LightPreview @Composable
private fun StartingLight() = PreviewTheme(false) { StartingScreen {} }
