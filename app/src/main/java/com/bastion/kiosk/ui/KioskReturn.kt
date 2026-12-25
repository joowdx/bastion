package com.bastion.kiosk.ui

import android.app.Activity
import android.content.Intent
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.auth.AdminSession
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.config.orOnIoError
import com.bastion.kiosk.exit.OnDeviceExit
import com.bastion.kiosk.exit.OnDeviceExits
import kotlinx.coroutines.launch

/**
 * Leaves a session PIN or admin screen and goes back to the kiosk content (007 research R3). In
 * single-app the kiosk home would take its own resume as the pinned app ending and run its relaunch
 * path, so the pinned app's own task is brought forward instead.
 */
object KioskReturn {
    /**
     * Never in front of the pinned app without a way out of it (009 FR-009). With kiosk off the
     * kiosk home forwards Home instead: the PIN also shows then (001 FR-017). Pure.
     */
    fun bringsAppForward(
        kioskOn: Boolean,
        mode: KioskMode,
        fallbackShowing: Boolean,
        exits: Set<OnDeviceExit>,
    ): Boolean = kioskOn && mode == KioskMode.SINGLE_APP && !fallbackShowing && OnDeviceExits.enough(mode, exits)

    fun toKiosk(activity: Activity) {
        AdminSession.lock() // back in the kiosk, the admin asks for the PIN again (001 FR-017)
        val app = BastionApp.from(activity)
        app.scope.launch {
            // This screen must close even when the settings can't be read; the kiosk home then decides.
            val config = orOnIoError(KioskConfig(), "Bastion.Return", "config") { app.store.config() }
            val kioskOn = orOnIoError(false, "Bastion.Return", "state") { app.store.state().active }
            val exits = app.controller.onDeviceExits(config)
            val forward = bringsAppForward(kioskOn, config.mode, KioskHomeActivity.fallbackShowing, exits) &&
                bringForward(activity, config.cleanPackages(activity.packageName).firstOrNull())
            // Finishing alone can uncover the admin, a file picker or another task instead of the
            // kiosk home, so ask for the kiosk home itself. With the pinned app in front it must not
            // resume, so only the session admin under this screen closes.
            if (forward) SessionAdminActivity.onScreen()?.finish() else KioskHomeActivity.open(activity)
            activity.finish()
            // The kiosk home, which also does this, may not resume here (002 research R8).
            if (app.controller.filePickerPackage() != null) app.controller.allowFilePicker(null)
        }
    }

    /** Brings the app's existing task forward; lock task is left as it is. */
    private fun bringForward(activity: Activity, pkg: String?): Boolean {
        val intent = pkg?.let { activity.packageManager.getLaunchIntentForPackage(it) } ?: return false
        return runCatching { activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
