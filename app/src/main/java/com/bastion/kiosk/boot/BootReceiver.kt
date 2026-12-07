package com.bastion.kiosk.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.ui.AdminActivity
import com.bastion.kiosk.ui.KioskHomeActivity
import com.bastion.kiosk.update.UpdateInstaller
import kotlinx.coroutines.launch

/**
 * Backup path for the boot decision; KioskHomeActivity runs it first when Bastion is HOME (R4).
 * Also brings kiosk mode back after Bastion is updated: the update kills Bastion, which ends lock
 * task and leaves the previous launcher showing until HOME is pressed (FR-012a). After an update
 * Bastion installed itself with kiosk off, it reopens the admin screen (004 contracts/update-ui.md).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = BastionApp.from(context)
        val work: suspend () -> Unit = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> { { app.controller.handleBootIfNeeded() } }
            // Device owner apps may start activities from the background.
            Intent.ACTION_MY_PACKAGE_REPLACED -> { { afterUpdate(context, app); app.schedule.reconcile() } }
            else -> return
        }
        val pending = goAsync()
        app.scope.launch {
            try { work() } finally { pending.finish() }
        }
    }

    private suspend fun afterUpdate(context: Context, app: BastionApp) {
        UpdateInstaller.apkFile(context).delete()
        UpdateInstaller.sumFile(context).delete()
        if (app.controller.resumeAfterUpdate()) {
            KioskHomeActivity.open(context)
            return
        }
        if (app.store.updateState().pendingTo != null) {
            app.store.setPendingUpdate(null)
            app.store.setLatestRelease(null, null)
            app.controller.reapply() // restores any install restriction lifted for the session
            AdminActivity.open(context, unlocked = false) // kiosk is off: no PIN, as before
        }
    }
}
