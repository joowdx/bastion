package com.bastion.kiosk.policy

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.BatteryManager
import android.provider.Settings
import android.util.Log
import com.bastion.kiosk.admin.BastionAdminReceiver
import com.bastion.kiosk.ui.KioskHomeActivity

/**
 * The [permissions] whose grant state isn't [wanted] yet. Setting each one is a slow call, and most
 * plans change none. One that can't be read (null) is set anyway.
 */
internal fun permissionsToSet(permissions: List<String>, wanted: Int, current: (String) -> Int?): List<String> =
    permissions.filter { current(it) != wanted }

/** [KioskPolicy] backed by DevicePolicyManager (research R2, R3, R7). */
class DpmKioskPolicy(private val context: Context) : KioskPolicy {
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = BastionAdminReceiver.component(context)
    private val home = ComponentName(context, KioskHomeActivity::class.java)

    override fun isDeviceOwner(): Boolean = dpm.isDeviceOwnerApp(context.packageName)

    override fun setLockTaskPackages(packages: List<String>) = guard("lockTaskPackages") {
        dpm.setLockTaskPackages(admin, packages.toTypedArray())
    }

    override fun setLockTaskFeatures(flags: Int) = guard("lockTaskFeatures") {
        dpm.setLockTaskFeatures(admin, flags)
    }

    override fun setStatusBarDisabled(disabled: Boolean): Boolean =
        runCatching { dpm.setStatusBarDisabled(admin, disabled) }
            .onFailure { Log.w(TAG, "statusBar", it) }
            .getOrDefault(false)

    override fun setUserRestriction(key: String, enabled: Boolean) = guard("restriction $key") {
        if (enabled) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
    }

    override fun setCameraDisabled(disabled: Boolean) = guard("camera") {
        dpm.setCameraDisabled(admin, disabled)
    }

    override fun setStayOnWhilePluggedIn(enabled: Boolean) = guard("stayOn") {
        val value = if (enabled) {
            BatteryManager.BATTERY_PLUGGED_AC or BatteryManager.BATTERY_PLUGGED_USB or
                BatteryManager.BATTERY_PLUGGED_WIRELESS
        } else {
            0
        }
        dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, value.toString())
    }

    override fun setPersistentHome(enabled: Boolean, launcher: String?) = guard("home") {
        // Clear every Home rule Bastion may have set, whichever launcher it pointed at before.
        homePackages().forEach { dpm.clearPackagePersistentPreferredActivities(admin, it) }
        val target = if (enabled) home else launcher?.let(ComponentName::unflattenFromString)
        if (target != null) {
            val filter = IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
            }
            // Android also makes target the default Home app (PreferredActivityHelper
            // .updateDefaultHomeNotLocked); Android skips it if the package isn't installed.
            dpm.addPersistentPreferredActivity(admin, filter, target)
        }
    }

    private fun homePackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .toSet() + context.packageName
    }

    override fun setAppPermissionsGranted(pkg: String, granted: Boolean) {
        val state = if (granted) {
            DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
        } else {
            DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT
        }
        val current = { permission: String ->
            runCatching { dpm.getPermissionGrantState(admin, pkg, permission) }.getOrNull()
        }
        permissionsToSet(runtimePermissions(pkg), state, current).forEach { permission ->
            // Some permissions (hard-restricted SMS and call log ones) can't be granted; skip them.
            guard("permission $pkg $permission") {
                if (!dpm.setPermissionGrantState(admin, pkg, permission, state)) {
                    Log.w(TAG, "permission $pkg $permission not set")
                }
            }
        }
    }

    override fun grantPermission(pkg: String, permission: String): Boolean =
        runCatching {
            dpm.setPermissionGrantState(admin, pkg, permission, DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED)
        }
            .onFailure { Log.w(TAG, "grant $pkg $permission", it) }
            .getOrDefault(false)
            .also { if (!it) Log.w(TAG, "permission $pkg $permission not granted") }

    /** Runtime (dangerous) permissions [pkg] declares; empty if it isn't installed. */
    private fun runtimePermissions(pkg: String): List<String> {
        val pm = context.packageManager
        val requested = try {
            @Suppress("DEPRECATION") // The flags overload needs API 33.
            pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } ?: return emptyList()
        return requested.filter { name ->
            runCatching { pm.getPermissionInfo(name, 0).protection == PermissionInfo.PROTECTION_DANGEROUS }
                .getOrDefault(false)
        }
    }

    override fun hasUserRestriction(key: String): Boolean =
        dpm.getUserRestrictions(admin).getBoolean(key, false)

    override fun clearDeviceOwner(): Boolean = try {
        @Suppress("DEPRECATION") // Still the only way for the owner to step down on API 28-37.
        dpm.clearDeviceOwnerApp(context.packageName)
        !dpm.isDeviceOwnerApp(context.packageName)
    } catch (e: SecurityException) {
        Log.w(TAG, "clearDeviceOwnerApp failed", e)
        false
    }

    override fun activeAdminPackages(): List<String> =
        runCatching { dpm.activeAdmins?.map { it.packageName } }.getOrNull().orEmpty()

    /** One failed call is logged and never stops the rest (contracts/kiosk-policy.md). */
    private inline fun guard(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: SecurityException) {
            Log.w(TAG, "policy call failed: $what", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "policy call failed: $what", e)
        }
    }

    private companion object { const val TAG = "Bastion.Dpm" }
}
