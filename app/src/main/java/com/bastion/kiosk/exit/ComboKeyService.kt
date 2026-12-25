package com.bastion.kiosk.exit

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.bastion.kiosk.ui.PinActivity
import com.bastion.kiosk.ui.SessionPinActivity
import android.content.Intent
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.ui.KioskHomeActivity
import kotlinx.coroutines.launch

/**
 * Reads hardware keys only to detect the admin exit combo (constitution I exception, R5).
 * Never consumes a key and never reads window content.
 */
class ComboKeyService : AccessibilityService() {
    private val detector = ComboDetector()
    private val handler = Handler(Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            if (detector.check(SystemClock.uptimeMillis())) openPin()
            if (detector.isHolding) handler.postDelayed(this, 100)
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> ComboDetector.Key.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> ComboDetector.Key.VOLUME_DOWN
            else -> return false
        }
        val pressed = event.action == KeyEvent.ACTION_DOWN
        if (detector.onKey(key, pressed, event.eventTime)) openPin()
        handler.removeCallbacks(poll)
        if (detector.isHolding) handler.postDelayed(poll, 100)
        return false
    }

    /** During a session the PIN opens in the kiosk home's task (007 research R3). */
    private fun openPin() {
        val app = BastionApp.from(this)
        app.scope.launch {
            if (app.store.state().active) SessionPinActivity.open(this@ComboKeyService) else PinActivity.open(this@ComboKeyService)
        }
    }

    override fun onServiceConnected() {
        unbound = false
        KioskHomeActivity.onExitsChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    /**
     * FR-008b: the combo is gone, so bring Bastion's fallback (with the corner gesture) forward,
     * unless the notification-shade exit still works (009 FR-009).
     */
    override fun onUnbind(intent: Intent?): Boolean {
        unbound = true
        handler.removeCallbacks(poll)
        val app = BastionApp.from(this)
        app.scope.launch {
            val config = app.store.config()
            if (app.store.state().active && config.mode == KioskMode.SINGLE_APP &&
                OnDeviceExit.SHADE !in app.controller.onDeviceExits(config)
            ) {
                KioskHomeActivity.open(this@ComboKeyService)
            }
        }
        return super.onUnbind(intent)
    }

    companion object {
        /** Android unbound the service and hasn't connected it again. */
        @Volatile private var unbound = false

        /** Whether the combo works: turned on, and not unbound since. */
        fun isEnabled(context: Context): Boolean = !unbound && isTurnedOn(context)

        /** Whether it is on in Accessibility settings, which can still list an unbound service. */
        fun isTurnedOn(context: Context): Boolean {
            val me = ComponentName(context, ComboKeyService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
