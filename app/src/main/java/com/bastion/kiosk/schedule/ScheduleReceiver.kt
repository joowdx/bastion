package com.bastion.kiosk.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Kiosk hours alarms and clock changes (research R5, R7). */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Unit
            else -> return
        }
        // TODO(009 T034): reconcile the schedule.
    }
}
