package com.bastion.kiosk.recovery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.ui.AdminActivity
import kotlinx.coroutines.launch

/**
 * Lost-PIN recovery over adb (FR-018, research R8). Protected by android.permission.DUMP in the
 * manifest, which the adb shell holds and normal apps cannot get.
 */
class RecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val app = BastionApp.from(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                app.controller.stop()
                app.store.clearPin()
                Log.i("Bastion.Recovery", "kiosk stopped and PIN cleared via adb")
                AdminActivity.open(context, unlocked = true)
            } finally {
                pending.finish()
            }
        }
    }

    companion object { const val ACTION = "com.bastion.kiosk.action.RECOVER" }
}
