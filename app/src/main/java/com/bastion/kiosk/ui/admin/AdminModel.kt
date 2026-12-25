package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.appcontrol.AppControlSetup
import com.bastion.kiosk.appcontrol.RunPhase
import com.bastion.kiosk.appcontrol.StoredStatus
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskState
import com.bastion.kiosk.config.KnoxLicense
import com.bastion.kiosk.exit.OnDeviceExit
import com.bastion.kiosk.exit.OnDeviceExits
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.policy.KioskSwitch
import com.bastion.kiosk.policy.StartProblem

/** What the update rows show (004 contracts/update-ui.md). */
data class UpdateUi(
    val latestVersion: String? = null,
    val latestNotes: String? = null,
    val checking: Boolean = false,
    val checkResult: String? = null,
    val progress: String? = null,
    /** 0–100 while downloading; null when the progress has no percentage. */
    val progressPercent: Int? = null,
    val error: String? = null,
)

/** What the app control rows and status card show (006 contracts/admin-ui.md). */
data class AppControlUi(
    val setup: AppControlSetup = AppControlSetup.NOT_READY,
    val phase: RunPhase = RunPhase.Idle,
    val status: StoredStatus = StoredStatus(),
    /** Labels for [StoredStatus.failedApps]. */
    val failedLabels: List<String> = emptyList(),
    /** Remove device owner is restoring apps first (up to 60 s). */
    val removingOwner: Boolean = false,
)

/** Result line shown under Export / Import (002 FR-014). */
data class TransferMessage(val text: String, val isError: Boolean = false)

/** Everything the admin home and pages read; built by AdminActivity. */
data class AdminUi(
    val config: KioskConfig,
    val state: KioskState,
    val hasPin: Boolean,
    val knox: KnoxLicense,
    val knoxAvailable: Boolean,
    val deviceOwner: Boolean,
    val comboOn: Boolean,
    val selfPackage: String,
    val update: UpdateUi,
    val transferMessage: TransferMessage?,
    val pendingImport: ImportPreview?,
    val ownerMessage: String?,
    /** The running start or stop, if any (007 data-model.md KioskSwitch). */
    val switching: KioskSwitch = KioskSwitch.IDLE,
    val appControl: AppControlUi = AppControlUi(),
    /** 009: Bastion's notifications allowed and its exit channel on (ExitNotifier.usable). */
    val notificationsUsable: Boolean = true,
    /** 009 kiosk hours: the stored hold and skipped start, and whether alarms are exact. */
    val hours: HoursUi = HoursUi(),
    /** Chosen apps that can't be opened on this device, usually because they aren't installed. */
    val missingApps: List<String> = emptyList(),
) {
    /** Kiosk off and Bastion able to manage the device (004 FR-009a). */
    val manage: Boolean get() = !state.active && deviceOwner

    /** The same checks as KioskController.startProblems, read live from the screen's state. */
    val liveProblems: List<StartProblem>
        get() = buildList {
            if (!deviceOwner) add(StartProblem.NOT_DEVICE_OWNER)
            if (!hasPin) add(StartProblem.NO_PIN)
            if (!config.hasRequiredApps(selfPackage)) add(StartProblem.NO_APPS)
            if (!OnDeviceExits.enough(config.mode, onDeviceExits)) add(StartProblem.NO_DEVICE_EXIT)
        }

    /** Why the shade exit can't work right now, or null (009 contracts/admin-ui.md "Kiosk › Exit group"). */
    val shadeBlock: ShadeBlock?
        get() = when {
            !notificationsUsable -> ShadeBlock.NOTIFICATIONS_BLOCKED
            knoxAvailable && knox.status == KnoxStatus.ACTIVE && config.fullScreen && config.knox.hideSystemBars ->
                ShadeBlock.KNOX_HIDES_BARS
            else -> null
        }

    /** The same set as KioskController.onDeviceExits (009 data-model.md OnDeviceExits). */
    val onDeviceExits: Set<OnDeviceExit>
        get() = OnDeviceExits.available(comboOn, config.shadeExit, shadeBlock == null)
}

/** 009: why the shade exit is turned on but can't be used. */
enum class ShadeBlock { NOTIFICATIONS_BLOCKED, KNOX_HIDES_BARS }

/** On rows that open Android Settings, which lock task blocks while kiosk runs. */
const val STOP_KIOSK_TO_CHANGE = "Stop kiosk to change this"

fun ShadeBlock.message() = when (this) {
    ShadeBlock.NOTIFICATIONS_BLOCKED -> "Bastion's notifications are blocked"
    ShadeBlock.KNOX_HIDES_BARS -> "Hidden by Knox system bars"
}

/** What the admin screens can ask AdminActivity to do. Every callback keeps its v0.5.0 behaviour. */
interface AdminActions {
    fun change(transform: (KioskConfig) -> KioskConfig)
    fun setPin(pin: String)
    fun openAccessibility()
    fun openSelfProvision()
    fun openAppControlSetup()
    fun start()
    fun stop()
    fun backToKiosk()
    fun export()
    fun import()
    fun confirmImport()
    fun cancelImport()
    suspend fun verifyPin(pin: String): PinGate.Result
    fun checkUpdates()
    fun install()
    fun removeOwner()
    fun activateKnox(key: String)
    /**
     * 009 research R3: grants Bastion's notifications back. If they stay blocked and [openSettings]
     * is set, opens Bastion's notification settings so the admin can turn them on.
     */
    fun allowNotifications(openSettings: Boolean = true)
}

fun StartProblem.message() = when (this) {
    StartProblem.NOT_DEVICE_OWNER -> "Bastion must be the device owner."
    StartProblem.NO_PIN -> "Set an admin PIN first."
    StartProblem.NO_APPS -> "Choose the app(s) for kiosk mode."
    StartProblem.NO_DEVICE_EXIT -> "Turn on the exit key combo or Exit from the notification shade."
}
