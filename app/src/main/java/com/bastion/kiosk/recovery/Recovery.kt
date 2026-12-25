package com.bastion.kiosk.recovery

import com.bastion.kiosk.policy.KioskSwitch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The adb recovery rules that need no Android (001 research R8). */
object Recovery {
    private const val TRIES = 3

    /** With [TRIES], 4.5 s of waiting at most: well inside the 10 s a broadcast may take. */
    const val WAIT_MS = 1_500L

    /**
     * Runs [stop], which returns false without doing anything while another switch runs; then waits
     * for that one and tries again. False when kiosk was not stopped. Only the waiting is limited:
     * a stop that has begun always finishes.
     */
    suspend fun stopWhenFree(switching: StateFlow<KioskSwitch>, stop: suspend () -> Boolean): Boolean {
        repeat(TRIES) {
            if (stop()) return true
            withTimeoutOrNull(WAIT_MS) { switching.first { it == KioskSwitch.IDLE } }
        }
        return stop()
    }

    /** The log line: says only what happened. */
    fun report(stopped: Boolean, pinCleared: Boolean): String {
        val kiosk = if (stopped) "kiosk stopped" else "kiosk NOT stopped, it may still be on"
        val pin = if (pinCleared) "PIN cleared" else "PIN NOT cleared"
        return "$kiosk and $pin via adb"
    }
}
