package com.bastion.kiosk.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.BastionApp
import kotlinx.coroutines.launch

/**
 * Kiosk hours alarms and clock changes (research R5, R7). The WARNING alarm posts "Kiosk starts in
 * 1 minute" while kiosk is off (FR-016); everything else, RETRY included, reconciles.
 */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = BastionApp.from(context)
        val work: suspend () -> Unit = when (intent.action) {
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> { { app.schedule.reconcile() } }
            else -> when (AlarmKind.fromAction(intent.action)) {
                AlarmKind.WARNING -> { { app.schedule.onWarning() } }
                AlarmKind.CHANGE, AlarmKind.RETRY -> { { app.schedule.reconcile() } }
                null -> return
            }
        }
        val pending = goAsync()
        app.scope.launch {
            try { work() } finally { pending.finish() }
        }
    }
}
