package com.bastion.kiosk.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import com.bastion.kiosk.BastionApp
import kotlinx.coroutines.launch

/**
 * Install session status (004 contracts/update-ui.md "Install" step 5). Success needs no work:
 * Android replaces Bastion and BootReceiver takes over on MY_PACKAGE_REPLACED.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_SUCCESS) return

        val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // A device owner should never be asked; treat it as a failure rather than prompting.
            Log.w(TAG, "install asked for user action; treating as failure")
            val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
            if (id >= 0) runCatching { context.packageManager.packageInstaller.abandonSession(id) }
        } else {
            Log.w(TAG, "install failed: status=$status $detail")
        }

        val app = BastionApp.from(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                app.store.setUpdateError("Android refused the update" + (detail?.let { ": $it" } ?: "."))
                app.store.setPendingUpdate(null)
                UpdateInstaller.apkFile(context).delete()
                UpdateInstaller.sumFile(context).delete()
                app.controller.reapply() // restores any install restriction lifted for the session
            } finally {
                pending.finish()
            }
        }
    }

    private companion object { const val TAG = "UpdateInstallReceiver" }
}
