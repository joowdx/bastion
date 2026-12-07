package com.bastion.kiosk.policy

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.bastion.kiosk.appcontrol.AppControl
import com.bastion.kiosk.boot.BootAction
import com.bastion.kiosk.boot.BootDecider
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.exit.ComboKeyService
import com.bastion.kiosk.exit.ExitNotice
import com.bastion.kiosk.exit.ExitNotifier
import com.bastion.kiosk.exit.OnDeviceExit
import com.bastion.kiosk.exit.OnDeviceExits
import com.bastion.kiosk.knox.KnoxPolicy
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.schedule.KioskSchedule
import com.bastion.kiosk.ui.AdminActivity
import com.bastion.kiosk.ui.KioskHomeActivity
import com.bastion.kiosk.update.UpdatePolicy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class StartProblem { NOT_DEVICE_OWNER, NO_PIN, NO_APPS, NO_DEVICE_EXIT }

/**
 * Who asked for a start or stop (009 research R8). Only MANUAL will write or clear a kiosk hours
 * hold; adb recovery, `onDisabled` and the session admin count as MANUAL.
 */
enum class SwitchSource { MANUAL, SCHEDULE, BOOT }

/** 006 T036: whether Bastion gave up device owner, and the apps whose restriction is still owed. */
data class OwnerRemoval(val removed: Boolean, val stillOwed: List<String> = emptyList())

/** Starts, stops and re-applies kiosk mode; the only caller of [KioskPolicy] and [KnoxPolicy]. */
class KioskController(
    private val context: Context,
    private val store: KioskConfigStore,
    private val policy: KioskPolicy,
    private val knox: KnoxPolicy,
    /** Where every policy and Knox call runs, so a switch never blocks the UI (007 research R1). */
    private val io: CoroutineDispatcher,
    /** 006 app control (animations in [applyPlan], restore before owner removal); null in tests. */
    private val appControl: () -> AppControl? = { null },
    /** 009: the shade exit's "Kiosk is on" notification, kept in step with every plan. */
    private val exitNotifier: () -> ExitNotifier,
    /** 009 kiosk hours: holds after manual switches, and the boot decision while hours are on. */
    private val schedule: () -> KioskSchedule? = { null },
) {
    private val self = context.packageName
    private val planner = KioskPlanner(self, Build.VERSION.SDK_INT)
    private val mutex = Mutex()
    private val gate = SwitchGate()

    /** Which start or stop is running; the admin screen shows progress from it (007 R5). */
    val switching: StateFlow<KioskSwitch> = gate.state

    /** Package let into lock task while the admin uses the file picker (002 research R8). */
    @Volatile private var filePicker: String? = null

    fun isDeviceOwner() = policy.isDeviceOwner()

    /** The file picker let into lock task right now, if any; 006 never quiets it. */
    fun filePickerPackage(): String? = filePicker

    /** Active device admins, through [KioskPolicy] (006 research R8). */
    fun activeAdminPackages(): List<String> = policy.activeAdminPackages()

    suspend fun startProblems(config: KioskConfig? = null): List<StartProblem> = buildList {
        @Suppress("NAME_SHADOWING") val config = config ?: store.config()
        if (!policy.isDeviceOwner()) add(StartProblem.NOT_DEVICE_OWNER)
        if (!store.hasPin.first()) add(StartProblem.NO_PIN)
        if (!config.hasRequiredApps(self)) add(StartProblem.NO_APPS)
        if (!OnDeviceExits.enough(config.mode, onDeviceExits(config))) {
            add(StartProblem.NO_DEVICE_EXIT) // FR-008a, 009 FR-008
        }
    }

    /** 009 data-model.md OnDeviceExits: the key combo and the shade exit that work right now. */
    suspend fun onDeviceExits(config: KioskConfig? = null): Set<OnDeviceExit> {
        @Suppress("NAME_SHADOWING") val config = config ?: store.config()
        return OnDeviceExits.available(
            comboOn = ComboKeyService.isEnabled(context),
            shadeExitOn = config.shadeExit,
            shadeUsable = config.shadeExit && exitNotifier().usable() && !knoxHidesStatusBar(config),
        )
    }

    /**
     * 009 research R3: grants Bastion's own notifications back through [KioskPolicy]. False when it
     * can't: not device owner, or below API 33 where notifications aren't a runtime permission.
     */
    suspend fun allowNotifications(): Boolean = withContext(io) {
        policy.isDeviceOwner() && Build.VERSION.SDK_INT >= 33 &&
            runCatching { policy.grantPermission(self, Permission.POST_NOTIFICATIONS) }.getOrDefault(false)
    }

    /** Knox hides the system bars in full screen, the shade with them (009 data-model.md). */
    private suspend fun knoxHidesStatusBar(config: KioskConfig): Boolean =
        config.fullScreen && config.knox.hideSystemBars && knox.isAvailable() &&
            store.knoxLicense.first().status == KnoxStatus.ACTIVE

    /**
     * Returns the problems that stopped it, an empty list when kiosk is now running, or null when
     * another start or stop is already running and this call did nothing (contracts/kiosk-switch.md).
     */
    suspend fun start(source: SwitchSource = SwitchSource.MANUAL): List<StartProblem>? {
        if (!gate.tryBegin(KioskSwitch.STARTING)) {
            Log.i(TAG, "busy")
            return null
        }
        val t0 = SystemClock.elapsedRealtime()
        val problems = try {
            withContext(NonCancellable + io) {
                mutex.withLock {
                    val config = store.config()
                    if (config.shadeExit) allowNotifications() // 009 R3: before the exit check
                    val problems = startProblems(config)
                    if (problems.isNotEmpty()) return@withLock problems
                    // 006 T031 (research R7): quieting other apps adds no wait here. Writing
                    // `active` is all it takes; BastionApp's collector schedules the job.
                    recordDefaultLauncher()
                    store.setActive(true)
                    applyPlan(config, active = true)
                    log("on-plan", t0)
                    withContext(Dispatchers.Main) { KioskHomeActivity.open(context) }
                    log("open-home", t0)
                    emptyList()
                }
            }
        } finally {
            gate.end()
            log("done", t0)
        }
        // 009 research R8: after the gate, so the schedule's own reconcile can switch if needed.
        if (source == SwitchSource.MANUAL && problems.isEmpty()) schedule()?.recordManual(active = true)
        return problems
    }

    /**
     * Stops kiosk (007 research R2). [leaveLockTask] ends lock task from the session admin on
     * screen, so Android keeps that screen; only the session admin passes one. Without it the
     * off plan's empty allowlist ends lock task, as before 007. Does nothing if a switch is running.
     */
    suspend fun stop(
        source: SwitchSource = SwitchSource.MANUAL,
        leaveLockTask: (suspend () -> Unit)? = null,
    ) {
        if (!gate.tryBegin(KioskSwitch.STOPPING)) {
            Log.i(TAG, "busy")
            return
        }
        val t0 = SystemClock.elapsedRealtime()
        try {
            withContext(NonCancellable + io) {
                mutex.withLock {
                    store.setActive(false)
                    val steps = StopSequence.steps(lockTaskActive(), leaveLockTask != null)
                    StopSequence.run(
                        steps = steps,
                        policy = policy,
                        self = self,
                        leave = leaveLockTask?.let { leave -> { withContext(Dispatchers.Main) { leave() } } },
                        applyOffPlan = { applyPlan(store.config(), active = false) },
                        log = { log(it, t0) },
                    )
                }
            }
        } finally {
            gate.end()
            log("done", t0)
        }
        if (source == SwitchSource.MANUAL) schedule()?.recordManual(active = false) // 009 research R8
    }

    private fun lockTaskActive(): Boolean {
        if (!policy.isDeviceOwner()) return false
        val am = context.getSystemService(ActivityManager::class.java)
        return am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }

    private fun log(step: String, t0: Long) {
        Log.i(TAG, "$step ${SystemClock.elapsedRealtime() - t0}")
    }

    /** Re-applies the plan for the current state, e.g. after a settings change (FR-015). */
    suspend fun reapply() = mutex.withLock {
        if (!policy.isDeviceOwner()) return@withLock
        applyPlan(store.config(), store.state().active)
    }

    /**
     * Lets [pickerPackage] into lock task so the system file picker can open during a kiosk
     * session; pass null when the picker returns. No effect while kiosk is off.
     */
    suspend fun allowFilePicker(pickerPackage: String?) = mutex.withLock {
        filePicker = pickerPackage?.takeIf { it != self }
        if (!policy.isDeviceOwner()) return@withLock
        val state = store.state()
        if (state.active) applyPlan(store.config(), active = true)
    }

    /**
     * After Bastion itself is updated: Android ended lock task with the old process, so re-apply
     * the plan and report whether the kiosk screen should come back. True only if kiosk was on.
     * The plan is re-applied while off too, so a new release's off plan (such as giving Home back)
     * takes effect without a start and stop.
     */
    suspend fun resumeAfterUpdate(): Boolean {
        if (!policy.isDeviceOwner()) return false
        reapply()
        return store.state().active
    }

    /**
     * Stops kiosk mode and gives up device owner (004 FR-015). Refused while kiosk is on.
     *
     * 006 T036: after [stop], waits up to 60 s for the restore run ("Restoring apps…" shows
     * through `AppControl.phase`), puts the adb authorisation timeout back, deletes the stored
     * key, then clears device owner. Returns the apps still restricted so the admin can see them.
     */
    suspend fun removeDeviceOwner(): OwnerRemoval {
        if (!policy.isDeviceOwner()) return OwnerRemoval(removed = true)
        if (!UpdatePolicy.mayRemoveOwner(kioskActive = store.state().active)) return OwnerRemoval(removed = false)
        stop()
        val control = appControl()
        val owed = control?.restoreForOwnerRemoval().orEmpty()
        control?.forgetSetup()
        val removed = mutex.withLock {
            withContext(io) {
                // The launcher keeps the default Home; the rule itself goes with the owner.
                policy.setPersistentHome(enabled = false, launcher = null)
                policy.clearDeviceOwner()
            }
        }
        return OwnerRemoval(removed, owed)
    }

    /** Is [key] set right now? Lets the updater lift the install block for one session. */
    fun hasUserRestriction(key: String) = policy.isDeviceOwner() && policy.hasUserRestriction(key)

    /** Sets or clears one restriction outside a plan; [reapply] restores the planned state. */
    suspend fun setUserRestriction(key: String, enabled: Boolean) = mutex.withLock {
        withContext(io) { if (policy.isDeviceOwner()) policy.setUserRestriction(key, enabled) }
    }

    /**
     * Runs the boot decision once per boot (R4); safe to call from several entry points. While
     * kiosk hours are on, the schedule makes it under its own mutex and sets its alarms again (009 T035).
     */
    suspend fun handleBootIfNeeded(): BootAction? {
        val bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val hours = schedule()
        var scheduled = false
        val action = mutex.withLock {
            if (store.handledBootCount() == bootCount) return null
            store.setHandledBootCount(bootCount)
            val config = store.config()
            scheduled = hours != null && config.kioskHours.enabled
            if (scheduled) return@withLock null
            BootDecider.decide(
                bootBehavior = config.bootBehavior,
                lastActive = store.state().active,
                isDeviceOwner = policy.isDeviceOwner(),
                startable = startProblems(config).isEmpty(),
            )
        }
        if (scheduled) return hours?.reconcile(afterBoot = true)
        when (action) {
            null -> Unit
            BootAction.START_KIOSK -> start(SwitchSource.BOOT)
            BootAction.STAY_OFF -> stop(SwitchSource.BOOT)
            BootAction.OPEN_ADMIN -> {
                stop(SwitchSource.BOOT)
                AdminActivity.open(context, unlocked = false)
            }
        }
        return action
    }

    /**
     * Records the device's default launcher just before Bastion takes Home, so the off plan can
     * hand Home back to it. Skipped when Bastion or a chooser is the default; the earlier record
     * then stays.
     */
    private suspend fun recordDefaultLauncher() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = context.packageManager
            .resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: return
        if (info.packageName in setOf(self, "android", "com.android.settings")) return
        store.setPreviousLauncher("${info.packageName}/${info.name}")
    }

    /** Records the launcher Bastion replaces, so HOME can forward to it when kiosk is off. */
    suspend fun rememberPreviousLauncher() {
        if (store.state().previousLauncher != null) return
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val candidate = context.packageManager
            .queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo }
            .firstOrNull { it.packageName != self && it.packageName != "com.android.settings" }
            ?: return
        store.setPreviousLauncher("${candidate.packageName}/${candidate.name}")
    }

    /** 009 T014: the exit notification follows every plan: start, each stop route and reapply. */
    private suspend fun applyPlan(config: KioskConfig, active: Boolean) =
        ExitNotice.around(exitNotifier(), config.shadeExit, active) { applyPolicies(config, active) }

    private suspend fun applyPolicies(config: KioskConfig, active: Boolean) = withContext(io) {
        // 006 T043: animations off during kiosk, back afterwards. Settings only, no adb (R7).
        appControl()?.animations?.apply(off = active && config.hardening.noAnimations)
        if (!policy.isDeviceOwner()) return@withContext
        val knoxReady = knox.isAvailable() &&
            store.knoxLicense.first().status == KnoxStatus.ACTIVE
        val plan = planner.plan(
            config, active, knoxReady, listOfNotNull(filePicker), store.state().previousLauncher,
        )

        PlanApplier.apply(policy, plan)

        if (knox.isAvailable()) {
            val ok = knox.apply(plan.knox)
            knox.setVolumeKeyReports(active && knoxReady)
            if (!ok && knoxReady) {
                store.setKnoxLicense(null, KnoxStatus.FAILED, "Knox refused the policy; license may have lapsed")
            }
        }
    }

    private companion object {
        const val TAG = "Bastion.Switch"
    }
}
