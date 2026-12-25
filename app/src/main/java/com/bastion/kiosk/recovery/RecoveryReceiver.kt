package com.bastion.kiosk.recovery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.ui.AdminActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Lost-PIN recovery over adb (FR-018, research R8). Protected by android.permission.DUMP in the
 * manifest, which the adb shell holds and normal apps cannot get. Each step runs whatever happened
 * to the one before: this is the last way out.
 */
class RecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val app = BastionApp.from(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                val stopped = done("stop") {
                    Recovery.stopWhenFree(app.controller.switching) { app.controller.stop() }
                }
                val pinCleared = done("clear PIN") {
                    app.store.clearPin()
                    app.pinAttempts.reset()
                    true
                }
                Log.i(TAG, Recovery.report(stopped, pinCleared))
                done("open admin") {
                    AdminActivity.open(context, unlocked = true, clearTask = true)
                    true
                }
            } finally {
                pending.finish()
            }
        }
    }

    /** False when [step] failed or says it did nothing. */
    private suspend fun done(name: String, step: suspend () -> Boolean): Boolean = try {
        step()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "$name failed", e)
        false
    }

    companion object {
        const val ACTION = "com.bastion.kiosk.action.RECOVER"
        private const val TAG = "Bastion.Recovery"
    }
}
