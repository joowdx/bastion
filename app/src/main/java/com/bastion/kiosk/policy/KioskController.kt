package com.bastion.kiosk.policy

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import com.bastion.kiosk.boot.BootAction
import com.bastion.kiosk.boot.BootDecider
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskConfigStore
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.ComboKeyService
import com.bastion.kiosk.knox.KnoxPolicy
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.ui.AdminActivity
import com.bastion.kiosk.ui.KioskHomeActivity
import com.bastion.kiosk.update.UpdatePolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class StartProblem { NOT_DEVICE_OWNER, NO_PIN, NO_APPS, COMBO_SERVICE_OFF }

/** Starts, stops and re-applies kiosk mode; the only caller of [KioskPolicy] and [KnoxPolicy]. */
class KioskController(
    private val context: Context,
    private val store: KioskConfigStore,
    private val policy: KioskPolicy,
    private val knox: KnoxPolicy,
) {
    private val self = context.packageName
    private val planner = KioskPlanner(self)
    private val mutex = Mutex()

    /** Package let into lock task while the admin uses the file picker (002 research R8). */
    @Volatile private var filePicker: String? = null

    fun isDeviceOwner() = policy.isDeviceOwner()

    suspend fun startProblems(config: KioskConfig? = null): List<StartProblem> = buildList {
        @Suppress("NAME_SHADOWING") val config = config ?: store.config()
        if (!policy.isDeviceOwner()) add(StartProblem.NOT_DEVICE_OWNER)
        if (!store.hasPin.first()) add(StartProblem.NO_PIN)
        if (!config.hasRequiredApps(self)) add(StartProblem.NO_APPS)
        if (config.mode == KioskMode.SINGLE_APP && !ComboKeyService.isEnabled(context)) {
            add(StartProblem.COMBO_SERVICE_OFF) // FR-008a
        }
    }

    /** Returns the problems that stopped it, or an empty list when kiosk is now running. */
    suspend fun start(): List<StartProblem> = mutex.withLock {
        val config = store.config()
        val problems = startProblems(config)
        if (problems.isNotEmpty()) return problems
        store.setActive(true)
        applyPlan(config, active = true)
        KioskHomeActivity.open(context)
        emptyList()
    }

    suspend fun stop() = mutex.withLock {
        store.setActive(false)
        applyPlan(store.config(), active = false)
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
     */
    suspend fun resumeAfterUpdate(): Boolean {
        if (!policy.isDeviceOwner() || !store.state().active) return false
        reapply()
        return true
    }

    /**
     * Stops kiosk mode and gives up device owner (004 FR-015). Refused while kiosk is on; returns
     * true once Bastion is no longer device owner.
     */
    suspend fun removeDeviceOwner(): Boolean {
        if (!policy.isDeviceOwner()) return true
        if (!UpdatePolicy.mayRemoveOwner(kioskActive = store.state().active)) return false
        stop()
        return mutex.withLock { policy.clearDeviceOwner() }
    }

    /** Is [key] set right now? Lets the updater lift the install block for one session. */
    fun hasUserRestriction(key: String) = policy.isDeviceOwner() && policy.hasUserRestriction(key)

    /** Sets or clears one restriction outside a plan; [reapply] restores the planned state. */
    suspend fun setUserRestriction(key: String, enabled: Boolean) = mutex.withLock {
        if (policy.isDeviceOwner()) policy.setUserRestriction(key, enabled)
    }

    /** Runs the boot decision once per boot (R4); safe to call from several entry points. */
    suspend fun handleBootIfNeeded(): BootAction? {
        val bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val action = mutex.withLock {
            if (store.handledBootCount() == bootCount) return null
            store.setHandledBootCount(bootCount)
            val config = store.config()
            BootDecider.decide(
                bootBehavior = config.bootBehavior,
                lastActive = store.state().active,
                isDeviceOwner = policy.isDeviceOwner(),
                startable = startProblems(config).isEmpty(),
            )
        }
        when (action) {
            BootAction.START_KIOSK -> start()
            BootAction.STAY_OFF -> stop()
            BootAction.OPEN_ADMIN -> {
                stop()
                AdminActivity.open(context, unlocked = false)
            }
        }
        return action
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

    private suspend fun applyPlan(config: KioskConfig, active: Boolean) {
        if (!policy.isDeviceOwner()) return
        val knoxReady = knox.isAvailable() &&
            store.knoxLicense.first().status == KnoxStatus.ACTIVE
        val plan = planner.plan(config, active, knoxReady, listOfNotNull(filePicker))

        PlanApplier.apply(policy, plan)

        if (knox.isAvailable()) {
            val ok = knox.apply(plan.knox)
            knox.setVolumeKeyReports(active && knoxReady)
            if (!ok && knoxReady) {
                store.setKnoxLicense(null, KnoxStatus.FAILED, "Knox refused the policy; license may have lapsed")
            }
        }
    }
}
