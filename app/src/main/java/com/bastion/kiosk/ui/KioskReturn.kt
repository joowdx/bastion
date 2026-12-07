package com.bastion.kiosk.ui

import android.app.Activity
import android.content.Intent
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.config.KioskMode
import kotlinx.coroutines.launch

/**
 * Leaves a session PIN or admin screen and goes back to the kiosk content without resuming the
 * kiosk home (007 research R3). In single-app the kiosk home would take that as the pinned app
 * ending and run its relaunch path, so the pinned app's own task is brought forward first.
 */
object KioskReturn {
    fun toKiosk(activity: Activity) {
        val app = BastionApp.from(activity)
        app.scope.launch {
            val config = app.store.config()
            if (config.mode == KioskMode.SINGLE_APP && !KioskHomeActivity.fallbackShowing) {
                val pkg = config.cleanPackages(activity.packageName).firstOrNull()
                val intent = pkg?.let { activity.packageManager.getLaunchIntentForPackage(it) }
                // Brings the app's existing task forward; lock task is left as it is.
                if (intent != null) runCatching { activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            activity.finish()
        }
    }
}
