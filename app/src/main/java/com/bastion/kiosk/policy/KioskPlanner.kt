package com.bastion.kiosk.policy

import com.bastion.kiosk.config.KioskConfig

/**
 * Turns a config and an on/off state into a [PolicyPlan] (research R2, R3, R4, R7).
 * Pure: no Android calls, so every rule here is unit-tested.
 */
class KioskPlanner(
    private val selfPackage: String,
    /** The device's API level; POST_NOTIFICATIONS is a runtime permission from 33 (009 R3). */
    private val sdkInt: Int = Int.MAX_VALUE,
) {

    /**
     * [extraPackages] are let into lock task only while kiosk runs, e.g. the system file picker
     * while the admin exports or imports a configuration (002 research R8).
     *
     * [previouslyGranted] are the apps an earlier plan granted permissions to; those this plan
     * doesn't grant are released, so an app taken off the list doesn't keep locked permissions.
     */
    fun plan(
        config: KioskConfig,
        active: Boolean,
        knoxReady: Boolean = false,
        extraPackages: List<String> = emptyList(),
        previousLauncher: String? = null,
        previouslyGranted: Set<String> = emptySet(),
    ): PolicyPlan {
        val managed = managedRestrictions(config)
        val always = alwaysRestrictions(config)
        val apps = config.cleanPackages(selfPackage)
        val granted = apps.takeIf { active && config.hardening.grantAppPermissions }.orEmpty()
        val released = (apps + previouslyGranted).distinct() - granted.toSet() - selfPackage

        if (!active) {
            return PolicyPlan(
                lockTaskPackages = emptyList(),
                lockTaskFeatures = LockTaskFeature.NONE,
                statusBarDisabled = false,
                restrictionsOn = always,
                restrictionsOff = ALL_MANAGED - always,
                cameraDisabled = false,
                stayOnWhilePluggedIn = false,
                // Home only while kiosk runs: a Home hop through Bastion drops the close animation.
                bastionIsHome = false,
                launcherHome = previousLauncher?.takeIf {
                    '/' in it && it.substringBefore('/').let { pkg -> pkg.isNotEmpty() && pkg != selfPackage }
                },
                knox = KnoxPlan(),
                permissionsReleased = released,
            )
        }

        val on = managed + always
        return PolicyPlan(
            lockTaskPackages = (listOf(selfPackage) + apps + extraPackages)
                .filter { it.isNotBlank() }
                .distinct(),
            lockTaskFeatures = features(config),
            statusBarDisabled = true,
            restrictionsOn = on,
            restrictionsOff = ALL_MANAGED - on,
            cameraDisabled = config.hardening.disableCamera,
            stayOnWhilePluggedIn = config.hardening.keepScreenOn,
            bastionIsHome = true,
            permissionsGranted = granted,
            permissionsReleased = released,
            grants = selfGrants(config),
            knox = if (knoxReady) {
                KnoxPlan(
                    hideSystemBars = config.fullScreen && config.knox.hideSystemBars,
                    blockMultiWindow = config.knox.blockMultiWindow,
                    blockEdgeAndTaskManager = config.knox.blockEdgeAndTaskManager,
                    blockPowerOff = config.knox.blockPowerOff,
                )
            } else {
                KnoxPlan()
            },
        )
    }

    private fun features(config: KioskConfig): Int {
        // 009 research R1: the shade exit needs NOTIFICATIONS, which the platform refuses without
        // HOME. Home goes to Bastion's own home screen, which keeps the user in the kiosk; quick
        // settings stay off under lock task whatever the features.
        if (config.shadeExit) {
            return LockTaskFeature.SYSTEM_INFO or LockTaskFeature.NOTIFICATIONS or LockTaskFeature.HOME
        }
        // Otherwise home and overview stay off so users cannot leave the task.
        // Global actions (power menu) stay off; the power key still turns the screen off.
        var flags = LockTaskFeature.NONE
        if (config.effectiveStatusBar) flags = flags or LockTaskFeature.SYSTEM_INFO
        return flags
    }

    /** 009 research R3: the shade exit needs Bastion's own notifications, granted at every on plan. */
    private fun selfGrants(config: KioskConfig): List<PermissionGrant> =
        if (config.shadeExit && sdkInt >= POST_NOTIFICATIONS_SDK) {
            listOf(PermissionGrant(selfPackage, Permission.POST_NOTIFICATIONS))
        } else {
            emptyList()
        }

    private fun managedRestrictions(config: KioskConfig): Set<String> = buildSet {
        val h = config.hardening
        if (h.blockFactoryReset) add(Restriction.FACTORY_RESET)
        // Lock volume is VolumeLock: DISALLOW_ADJUST_VOLUME mutes the device, so it stays cleared.
        if (h.blockUsbTransfer) add(Restriction.USB_FILE_TRANSFER)
        if (h.blockAppInstalls) {
            add(Restriction.INSTALL_APPS)
            add(Restriction.UNINSTALL_APPS)
            add(Restriction.INSTALL_UNKNOWN_SOURCES)
        }
        if (h.blockWifiBluetoothChanges) {
            add(Restriction.CONFIG_WIFI)
            add(Restriction.CONFIG_BLUETOOTH)
        }
    }

    /** Applied whether or not kiosk runs, while Bastion is device owner (FR-016b). */
    private fun alwaysRestrictions(config: KioskConfig): Set<String> =
        if (config.hardening.blockSafeBoot) setOf(Restriction.SAFE_BOOT) else emptySet()

    companion object {
        private const val POST_NOTIFICATIONS_SDK = 33

        val ALL_MANAGED: Set<String> = setOf(
            Restriction.SAFE_BOOT,
            Restriction.FACTORY_RESET,
            Restriction.ADJUST_VOLUME,
            Restriction.USB_FILE_TRANSFER,
            Restriction.INSTALL_APPS,
            Restriction.UNINSTALL_APPS,
            Restriction.INSTALL_UNKNOWN_SOURCES,
            Restriction.CONFIG_WIFI,
            Restriction.CONFIG_BLUETOOTH,
        )
    }
}

/** Mirrors DevicePolicyManager.LOCK_TASK_FEATURE_* so the planner stays free of Android classes. */
object LockTaskFeature {
    const val NONE = 0
    const val SYSTEM_INFO = 1
    const val NOTIFICATIONS = 2
    const val HOME = 4
    const val OVERVIEW = 8
    const val GLOBAL_ACTIONS = 16
    const val KEYGUARD = 32
}

/** Mirrors android.Manifest.permission values the planner grants. */
object Permission {
    const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
}

/** Mirrors android.os.UserManager.DISALLOW_* string values. */
object Restriction {
    const val SAFE_BOOT = "no_safe_boot"
    const val FACTORY_RESET = "no_factory_reset"
    const val ADJUST_VOLUME = "no_adjust_volume"
    const val USB_FILE_TRANSFER = "no_usb_file_transfer"
    const val INSTALL_APPS = "no_install_apps"
    const val UNINSTALL_APPS = "no_uninstall_apps"
    const val INSTALL_UNKNOWN_SOURCES = "no_install_unknown_sources"
    const val CONFIG_WIFI = "no_config_wifi"
    const val CONFIG_BLUETOOTH = "no_config_bluetooth"
}
