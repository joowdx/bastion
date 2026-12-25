package com.bastion.kiosk.ui

import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.OnDeviceExit
import com.bastion.kiosk.exit.OnDeviceExits

/** Why the kiosk home shows its fallback instead of the pinned app. */
enum class FallbackCause { NO_EXIT, NO_APP, CANT_OPEN, KEEPS_STOPPING }

/** The kiosk home's fallback (001 FR-016). [pinned] is the app that was pinned when it came up. Pure. */
data class Fallback(val cause: FallbackCause, val pinned: String?, val message: String) {
    /**
     * Whether the cause is gone, so the kiosk home can carry on without Try again. An app that
     * keeps stopping clears only when a different one is pinned (001 FR-016a).
     */
    fun clears(mode: KioskMode, pinned: String?, launchable: Boolean, exits: Set<OnDeviceExit>): Boolean =
        mode != KioskMode.SINGLE_APP || when (cause) {
            FallbackCause.NO_EXIT -> OnDeviceExits.enough(mode, exits)
            FallbackCause.NO_APP -> pinned != null
            FallbackCause.CANT_OPEN -> launchable || pinned != this.pinned
            FallbackCause.KEEPS_STOPPING -> pinned != null && pinned != this.pinned
        }

    companion object {
        const val CORNER_TAPS = "Tap the top-left corner 5 times to open the admin PIN."

        /** [comboOn]: turned on in Accessibility settings, even if its service isn't running (009 FR-009). */
        fun noExitText(shadeExitOn: Boolean, comboOn: Boolean): String = when {
            shadeExitOn -> "Exit from the notification shade isn't working. $CORNER_TAPS"
            comboOn -> "The exit key combo isn't working. $CORNER_TAPS"
            else -> "No exit from the pinned app is turned on. $CORNER_TAPS"
        }
    }
}
