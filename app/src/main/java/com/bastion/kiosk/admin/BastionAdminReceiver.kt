package com.bastion.kiosk.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.BastionApp
import kotlinx.coroutines.launch

class BastionAdminReceiver : DeviceAdminReceiver() {
    /** Device owner removed: kiosk can no longer be enforced, so record it as off. */
    override fun onDisabled(context: Context, intent: Intent) {
        val app = BastionApp.from(context)
        app.exitNotifier.hideExit() // 009 FR-010: a stop route that applies no plan
        // 006 T035: setActive(false) is enough to restore quieted apps; BastionApp's collector
        // sees it and schedules the restore run (research R7).
        val pending = goAsync()
        app.scope.launch {
            try { app.store.setActive(false) } finally { pending.finish() }
        }
    }

    companion object {
        fun component(context: Context) = ComponentName(context, BastionAdminReceiver::class.java)
    }
}
