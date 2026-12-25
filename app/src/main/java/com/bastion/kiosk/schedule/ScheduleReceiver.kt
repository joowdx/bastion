package com.bastion.kiosk.schedule

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.BastionApp
import kotlinx.coroutines.launch

/**
 * Kiosk hours alarms, clock changes, and exact alarms being allowed again, which on API 31-32
 * replaces the late ones set without them (research R5, R7). The WARNING alarm posts "Kiosk starts
 * in 1 minute" while kiosk is off (FR-016); everything else, RETRY included, reconciles.
 */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = BastionApp.from(context)
        val work: suspend () -> Unit = when (intent.action) {
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> { { app.schedule.reconcile() } }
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
