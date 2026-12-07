package com.bastion.kiosk.exit

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Bastion's notifications or exit channel blocked or unblocked (research R9). */
class NotificationStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED,
            NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED,
            -> Unit
            else -> return
        }
        // TODO(009 T024): check the on-device exits while single-app kiosk runs.
    }
}
