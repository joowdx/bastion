package com.bastion.kiosk.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.ui.KioskHomeActivity
import kotlinx.coroutines.launch

/**
 * Backup path for the boot decision; KioskHomeActivity runs it first when Bastion is HOME (R4).
 * Also brings kiosk mode back after Bastion is updated: the update kills Bastion, which ends lock
 * task and leaves the previous launcher showing until HOME is pressed (FR-012a).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = BastionApp.from(context)
        val work: suspend () -> Unit = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> { { app.controller.handleBootIfNeeded() } }
            // Device owner apps may start activities from the background.
            Intent.ACTION_MY_PACKAGE_REPLACED -> { { if (app.controller.resumeAfterUpdate()) KioskHomeActivity.open(context) } }
            else -> return
        }
        val pending = goAsync()
        app.scope.launch {
            try { work() } finally { pending.finish() }
        }
    }
}
