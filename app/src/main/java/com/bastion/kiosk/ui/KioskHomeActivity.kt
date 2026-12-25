package com.bastion.kiosk.ui

import com.bastion.kiosk.ui.components.BusyIndicator
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.boot.BootAction
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.config.untilReadable
import com.bastion.kiosk.exit.ComboKeyService
import com.bastion.kiosk.exit.OnDeviceExits
import com.bastion.kiosk.policy.AppExits
import com.bastion.kiosk.policy.RelaunchTracker
import com.bastion.kiosk.ui.apps.LaunchableApp
import com.bastion.kiosk.ui.apps.GridApps
import com.bastion.kiosk.ui.components.RookMark
import com.bastion.kiosk.ui.theme.BastionShapes
import com.bastion.kiosk.ui.theme.BastionTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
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
    private val appExits by lazy { AppExits(this) }
    private var config by mutableStateOf<KioskConfig?>(null)
    private val fallbackState = mutableStateOf<Fallback?>(null)
    private var fallback: Fallback?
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
    /** Between onResume and onPause: nothing may open the pinned app over the PIN or admin screen. */
    private var resumed = false
    /** Goes up when the grid's apps may have changed, so the grid loads them again. */
    private var appsVersion by mutableIntStateOf(0)
    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.data?.schemeSpecificPart !in config?.allowedPackages.orEmpty()) return
            appsVersion++
            recheckFallback()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A rotation must not clear "stopped several times" (001 FR-016a).
        fallback = savedInstanceState?.savedFallback()
        // For the whole life of the screen: a change behind the PIN or another app counts too.
        ContextCompat.registerReceiver(this, packageReceiver, PACKAGE_CHANGES, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            BastionTheme {
                Surface(Modifier.fillMaxSize()) {
                    val c = config
                    val shown = fallback
                    when {
                        c == null -> Unit
                        shown != null -> FallbackScreen(
                            message = shown.message,
                            onRetry = { retry() },
                            onAdmin = { SessionPinActivity.open(this) },
                        )
                        c.mode == KioskMode.MULTI_APP ->
                            AppGrid(c.allowedPackages, appsVersion, onReload = { appsVersion++ }) { launch(it) }
                        else -> StartingScreen { SessionPinActivity.open(this) }
                    }
                }
            }
        }
        lifecycleScope.launch(app.storageErrors) {
            app.store.config.untilReadable("Bastion.Home").collect {
                config = it
                applyKioskWindow(it.fullScreen, it.hardening.keepScreenOn)
                recheckFallback()
            }
        }
        lifecycleScope.launch(app.storageErrors) { exitsChanged.collect { recheckFallback() } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        fallback?.let {
            outState.putStringArray(FALLBACK, arrayOf(it.cause.name, it.pinned, it.message))
        }
    }

    private fun Bundle.savedFallback(): Fallback? = getStringArray(FALLBACK)?.let { (cause, pinned, message) ->
        Fallback(FallbackCause.valueOf(cause), pinned, message)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePressed = true
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        lifecycleScope.launch(app.storageErrors) {
            val boot = app.controller.handleBootIfNeeded()
            if (isFinishing || isDestroyed) return@launch
            if (boot == BootAction.OPEN_ADMIN) {
                // The admin screen is already open; the normal launcher would cover it.
                finish()
                return@launch
            }
            // Back here, so no file picker is open any more (002 research R8).
            if (app.controller.filePickerPackage() != null) app.controller.allowFilePicker(null)
            val state = app.store.state()
            if (!state.active) {
                forwardHome(state.previousLauncher)
                return@launch
            }
            holdLockTask()
            val c = app.store.config()
            if (fallback != null) clearFallbackIfFixed(c) else if (c.mode == KioskMode.SINGLE_APP) onSingleAppResume(c)
        }
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        pendingLaunch?.cancel()
    }

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        super.onDestroy()
    }

    /** A package, the config or an on-device exit changed: the fallback's cause may be gone. */
    private fun recheckFallback() {
        if (!resumed || fallback == null) return
        lifecycleScope.launch(app.storageErrors) {
            if (app.store.state().active) clearFallbackIfFixed(app.store.config())
        }
    }

    private suspend fun clearFallbackIfFixed(c: KioskConfig) {
        val exits = app.controller.onDeviceExits(c)
        val shown = fallback ?: return
        if (!resumed) return
        val pinned = c.cleanPackages(packageName).firstOrNull()
        val launchable = pinned != null && packageManager.getLaunchIntentForPackage(pinned) != null
        when {
            shown.clears(c.mode, pinned, launchable, exits) -> retry()
            shown.cause == FallbackCause.NO_EXIT -> fallback = noExit(c, pinned) // the reason may differ now
        }
    }

    private fun noExit(c: KioskConfig, pinned: String?) = Fallback(
        FallbackCause.NO_EXIT, pinned, Fallback.noExitText(c.shadeExit, ComboKeyService.isTurnedOn(this)),
    )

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
        val exits = app.controller.onDeviceExits(c)
        if (!resumed) return // the PIN screen opened meanwhile; the next resume decides again
        val home = homePressed
        homePressed = false
        val pkg = c.cleanPackages(packageName).firstOrNull()
        // 009 FR-009: the fallback only when no on-device exit is left.
        if (!OnDeviceExits.enough(c.mode, exits)) {
            fallback = noExit(c, pkg)
            return
        }
        if (pkg == null) {
            fallback = Fallback(FallbackCause.NO_APP, null, "No app is pinned. Open the admin screen to choose one.")
            return
        }
        val endedAt = SystemClock.elapsedRealtime()
        pendingLaunch?.cancel()
        pendingLaunch = lifecycleScope.launch(app.storageErrors) {
            if (launchedPinned && !home) {
                // The delay also gives Android time to write the crash record.
                delay(RELAUNCH_DELAY_MS)
                val crashed = withContext(Dispatchers.IO) { appExits.crashedSince(pkg, launchedAtWall) }
                if (!tracker.onAppEnded(endedAt, launchedAt, crashed)) {
                    fallback = Fallback(FallbackCause.KEEPS_STOPPING, pkg, "The app stopped several times in a row.")
                    return@launch
                }
            }
            if (!launchPinned(pkg)) {
                fallback = Fallback(FallbackCause.CANT_OPEN, pkg, "The pinned app is not installed.")
            }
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
        lifecycleScope.launch(app.storageErrors) {
            val c = app.store.config()
            if (c.mode == KioskMode.SINGLE_APP) onSingleAppResume(c)
        }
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
        private const val FALLBACK = "fallback"

        private val PACKAGE_CHANGES get() = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }

        private val exitsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** An on-device exit may work again (001 FR-008b, 009 FR-009). */
        fun onExitsChanged() {
            exitsChanged.tryEmit(Unit)
        }

        /** True while the fallback screen shows; [KioskReturn] then comes back here. */
        @Volatile var fallbackShowing = false
            private set

        fun open(context: Context) {
            context.startActivity(
                Intent(context, KioskHomeActivity::class.java)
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
        CornerTaps(Modifier.align(AbsoluteAlignment.TopLeft), onTriggered = onAdmin)
    }
}

/**
 * The multi-app grid (research R10; FR-023): neutral, no title or brand mark. The top-left
 * corner stays clear for [CornerTaps] (FR-026).
 */
@Composable
private fun AppGrid(packages: List<String>, version: Int, onReload: () -> Unit, onLaunch: (String) -> Unit) {
    val context = LocalContext.current
    val iconPx = with(LocalDensity.current) { GridIcon.roundToPx() }
    val apps by produceState(remember { GridApps.startWith(packages) }, packages, version, iconPx) {
        value = withContext(Dispatchers.IO) { GridApps.load(context, packages, iconPx) }
    }
    AppGridContent(apps, onReload, onLaunch) { SessionPinActivity.open(context) }
}

private val GridIcon = 72.dp

@Composable
private fun AppGridContent(
    apps: List<LaunchableApp>?,
    onReload: () -> Unit,
    onLaunch: (String) -> Unit,
    onAdmin: () -> Unit,
) {
    if (apps?.isEmpty() == true) {
        FallbackScreen("None of the allowed apps is installed. Open the admin screen to choose others.", onReload, onAdmin)
        return
    }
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
                        Image(a.icon, contentDescription = null, Modifier.size(GridIcon))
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
        CornerTaps(Modifier.align(AbsoluteAlignment.TopLeft), onTriggered = onAdmin)
    }
}

private fun previewApps() = listOf("Menu", "Payments", "Loyalty card", "A very long app name that wraps").mapIndexed { i, label ->
    LaunchableApp("com.example.app$i", label, ImageBitmap(72, 72))
}

@DarkPreviews @Composable
private fun GridDark() = PreviewTheme(true) { AppGridContent(previewApps(), {}, {}, {}) }

@LightPreview @Composable
private fun GridLight() = PreviewTheme(false) { AppGridContent(previewApps(), {}, {}, {}) }

@DarkPreviews @Composable
private fun StartingDark() = PreviewTheme(true) { StartingScreen {} }

@LightPreview @Composable
private fun StartingLight() = PreviewTheme(false) { StartingScreen {} }
