package com.bastion.kiosk.knox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import com.bastion.kiosk.exit.ComboDetector
import com.bastion.kiosk.exit.LongPressPair
import com.bastion.kiosk.ui.PinActivity
import com.samsung.android.knox.custom.CustomDeviceManager

/** Turns Knox hard-key long-press reports into the exit combo (FR-022). */
class KnoxKeyReceiver : BroadcastReceiver() {
    private val pair = LongPressPair()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CustomDeviceManager.ACTION_HARD_KEY_REPORT) return
        val key = when (intent.getIntExtra(CustomDeviceManager.EXTRA_KEY_CODE, -1)) {
            KeyEvent.KEYCODE_VOLUME_UP -> ComboDetector.Key.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> ComboDetector.Key.VOLUME_DOWN
            else -> return
        }
        if (pair.onLongPress(key, SystemClock.elapsedRealtime())) PinActivity.open(context)
    }
}
