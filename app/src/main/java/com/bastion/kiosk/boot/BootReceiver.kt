package com.bastion.kiosk.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.BastionApp
import kotlinx.coroutines.launch

/** Backup path for the boot decision; KioskHomeActivity runs it first when Bastion is HOME (R4). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = BastionApp.from(context)
        val pending = goAsync()
        app.scope.launch {
            try { app.controller.handleBootIfNeeded() } finally { pending.finish() }
        }
    }
}
