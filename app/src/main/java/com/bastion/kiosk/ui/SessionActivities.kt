package com.bastion.kiosk.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.addCallback
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.policy.KioskSwitch
import java.lang.ref.WeakReference

/*
 * Session entries (007 research R3): while kiosk is on, the PIN and admin screens open inside the
 * kiosk home's task, so Bastion holds a single locked task. Stop kiosk can then leave lock task
 * from that task as the root, and Android keeps the admin screen on screen. Both use the package's
 * default task affinity and the standard launch mode (AndroidManifest.xml).
 */

/** The PIN screen during a kiosk session. */
class SessionPinActivity : PinActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { KioskReturn.toKiosk(this@SessionPinActivity) }
    }

    /**
     * Stays in this task: no NEW_TASK. [PinActivity] finishes this screen afterwards. CLEAR_TOP
     * replaces a session admin the exit combo or notification opened this PIN over, and its file picker.
     */
    override fun openAdmin() {
        startActivity(Intent(this, SessionAdminActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    override fun cancel() = KioskReturn.toKiosk(this)

    companion object {
        /** From the kiosk home or the exit combo; with the package affinity it joins the kiosk home's task. */
        fun open(context: Context) {
            context.startActivity(
                Intent(context, SessionPinActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
    }
}

/** The admin screen during a kiosk session; after Stop kiosk it stays, showing kiosk off. */
class SessionAdminActivity : AdminActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = WeakReference(this)
        onBackPressedDispatcher.addCallback(this) { back() }
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    /**
     * System Back on the admin home. While lock task runs it goes back to the kiosk content like
     * Back to kiosk, so the kiosk home never resumes mid-session. Ignored during a switch.
     */
    private fun back() {
        if (BastionApp.from(this).controller.switching.value != KioskSwitch.IDLE) return
        val am = getSystemService(ActivityManager::class.java)
        if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
            KioskReturn.toKiosk(this)
        } else {
            finish()
        }
    }

    override fun openPin() {
        startActivity(Intent(this, SessionPinActivity::class.java))
    }

    /**
     * Looks up the session admin on screen when the step runs; never captures this instance. A
     * rotation during the stop replaces it on the main thread, so the lookup gets the live one
     * (contracts/kiosk-switch.md Callers).
     */
    override fun leaveAction(): suspend () -> Unit = {
        (onScreen() ?: error("no session admin on screen")).stopLockTask()
    }

    companion object {
        @Volatile private var current: WeakReference<SessionAdminActivity>? = null

        /** The session admin instance on screen, if any. Read on the main thread. */
        fun onScreen(): SessionAdminActivity? = current?.get()
    }
}
