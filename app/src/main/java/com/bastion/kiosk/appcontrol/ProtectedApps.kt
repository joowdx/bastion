package com.bastion.kiosk.appcontrol

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView

/** One installed app as the protection rule sees it. */
data class InstalledApp(val pkg: String, val uid: Int, val persistent: Boolean)

/** Inputs to the pure rule. [holders] are the packages the Android gatherer found. */
data class ProtectedInputs(
    val self: String,
    val kioskPackages: Set<String>,
    /** The file picker while it is let into lock task (002 research R8), else null. */
    val filePicker: String?,
    /** IMEs, WebView, dialer and SMS holders, ACTION_DIAL/SETTINGS handlers, home, device admins. */
    val holders: Set<String>,
    val apps: List<InstalledApp>,
)

/** Apps Bastion never closes or restricts (data-model.md ProtectedApps, research R8). */
object ProtectedApps {
    /** Fixed system packages: System UI, settings, Play services, phone, installers, cell broadcast. */
    val ALWAYS = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.cellbroadcastreceiver",
        "com.android.cellbroadcastreceiver.module",
        "com.google.android.cellbroadcastreceiver",
        "com.android.cellbroadcastservice",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
    )

    /** First uid of ordinary apps (`Process.FIRST_APPLICATION_UID`). */
    const val FIRST_APPLICATION_UID = 10_000

    fun of(inputs: ProtectedInputs): Set<String> = buildSet {
        add(inputs.self)
        addAll(inputs.kioskPackages)
        inputs.filePicker?.let(::add)
        addAll(ALWAYS)
        addAll(inputs.holders)
        inputs.apps.filter { it.persistent || it.uid < FIRST_APPLICATION_UID }.forEach { add(it.pkg) }
    }
}

/**
 * Gathers the installed apps and the role holders on the device (research R8). Each source is
 * best effort: a failing lookup protects less only if Android itself refuses to say.
 */
class ProtectedAppsGatherer(context: Context) {
    private val app = context.applicationContext
    private val pm = app.packageManager

    fun installedApps(): List<InstalledApp> =
        pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS).map {
            InstalledApp(it.packageName, it.uid, it.flags and ApplicationInfo.FLAG_PERSISTENT != 0)
        }

    /**
     * [previousLauncher] is `KioskState.previousLauncher` (`pkg/activity`); [deviceAdmins] comes
     * from `KioskPolicy.activeAdminPackages()`, the only DevicePolicyManager caller.
     */
    fun holders(previousLauncher: String?, deviceAdmins: List<String>): Set<String> = buildSet {
        runCatching {
            app.getSystemService(InputMethodManager::class.java)?.inputMethodList?.forEach { add(it.packageName) }
        }
        runCatching { WebView.getCurrentWebViewPackage()?.packageName?.let(::add) }
        // RoleManager.getRoleHolders needs MANAGE_ROLE_HOLDERS (system only), so the dialer and
        // SMS holders come from TelecomManager and Telephony.Sms, which any app may read.
        runCatching { app.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(::add) }
        runCatching { Telephony.Sms.getDefaultSmsPackage(app)?.let(::add) }
        handlers(Intent(Intent.ACTION_DIAL)).forEach(::add)
        handlers(Intent(Settings.ACTION_SETTINGS)).forEach(::add)
        handlers(Intent(EMERGENCY_DIAL)).forEach(::add)
        previousLauncher?.substringBefore('/')?.takeIf { it.isNotEmpty() }?.let(::add)
        handlers(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)).forEach(::add)
        addAll(deviceAdmins)
    }

    private fun handlers(intent: Intent): List<String> = runCatching {
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }
    }.getOrDefault(emptyList())

    private companion object {
        /** `Intent.ACTION_DIAL_EMERGENCY` is hidden; this is its value. */
        const val EMERGENCY_DIAL = "com.android.phone.EmergencyDialer.DIAL"
    }
}
