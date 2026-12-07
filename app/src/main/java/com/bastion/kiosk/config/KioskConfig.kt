package com.bastion.kiosk.config

import com.bastion.kiosk.schedule.KioskHours

/** See data-model.md. */
enum class KioskMode { SINGLE_APP, MULTI_APP }

enum class BootBehavior { ALWAYS_KIOSK, RESTORE_PREVIOUS, OFF }

/** Bastion's own light/dark choice (data-model.md Appearance). Never read by kiosk policy. */
enum class Appearance {
    SYSTEM, LIGHT, DARK;

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

data class Hardening(
    val blockSafeBoot: Boolean = true,
    val blockFactoryReset: Boolean = true,
    val keepScreenOn: Boolean = true,
    val lockVolume: Boolean = false,
    val blockUsbTransfer: Boolean = false,
    val blockAppInstalls: Boolean = false,
    val disableCamera: Boolean = false,
    val blockWifiBluetoothChanges: Boolean = false,
    val grantAppPermissions: Boolean = false,
    /** 006 FR-001: close other apps and restrict their background work during kiosk. */
    val quietOtherApps: Boolean = false,
    /** 006 FR-015: animation scales at 0 during kiosk. */
    val noAnimations: Boolean = false,
)

/** Samsung-only extras, applied only when Knox is available and licensed (research R9). */
data class KnoxOptions(
    val hideSystemBars: Boolean = true,
    val blockMultiWindow: Boolean = true,
    val blockEdgeAndTaskManager: Boolean = true,
    val blockPowerOff: Boolean = false,
)

data class KioskConfig(
    val mode: KioskMode = KioskMode.SINGLE_APP,
    val allowedPackages: List<String> = emptyList(),
    val fullScreen: Boolean = true,
    val statusBar: Boolean = false,
    val bootBehavior: BootBehavior = BootBehavior.RESTORE_PREVIOUS,
    val hardening: Hardening = Hardening(),
    val knox: KnoxOptions = KnoxOptions(),
    val appearance: Appearance = Appearance.SYSTEM,
    /** 009 FR-001: an "Exit kiosk" notification in the shade during kiosk. */
    val shadeExit: Boolean = false,
    /** 009 FR-011: start and stop kiosk by itself at set times. */
    val kioskHours: KioskHours = KioskHours(),
) {
    /** Allowed packages with Bastion itself removed and duplicates dropped, order kept. */
    fun cleanPackages(self: String): List<String> =
        allowedPackages.filter { it.isNotBlank() && it != self }.distinct()

    /** Whether this config has the apps it needs to start (data-model.md KioskConfig.allowedPackages). */
    fun hasRequiredApps(self: String): Boolean {
        val apps = cleanPackages(self)
        return when (mode) {
            KioskMode.SINGLE_APP -> apps.size == 1
            KioskMode.MULTI_APP -> apps.isNotEmpty()
        }
    }

    /** The status bar setting only matters when full screen is off (data-model.md KioskConfig.statusBar). */
    val effectiveStatusBar: Boolean get() = statusBar && !fullScreen
}

data class KioskState(
    val active: Boolean = false,
    val changedAt: Long = 0L,
    val previousLauncher: String? = null,
)
