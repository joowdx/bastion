package com.bastion.kiosk.exit

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.ui.KioskHomeActivity
import kotlinx.coroutines.launch

/**
 * Bastion's notifications or exit channel blocked or unblocked (009 research R9, FR-009). While
 * single-app kiosk runs and no on-device exit is left, brings Bastion's screen forward with the
 * lost-exit message, as the key combo's unbind does (001 FR-008b).
 */
class NotificationStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED,
            NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED,
            -> Unit
            else -> return
        }
        val app = BastionApp.from(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                val config = app.store.config()
                val active = app.store.state().active
                // Unblocked again: the notification posted while blocked never showed.
                if (ExitNotice.wanted(config.shadeExit, active) && app.exitNotifier.usable()) {
                    app.exitNotifier.showExit()
                }
                if (active && config.mode == KioskMode.SINGLE_APP && app.controller.onDeviceExits(config).isEmpty()) {
                    KioskHomeActivity.open(context)
                } else {
                    KioskHomeActivity.onExitsChanged()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
