package com.bastion.kiosk.exit

import com.bastion.kiosk.config.KioskMode

/** A way to reach the admin PIN from the device itself, besides Bastion's own screen. */
enum class OnDeviceExit { COMBO, SHADE }

/** Which on-device exits work right now (009 data-model.md OnDeviceExits, FR-008, FR-009). Pure. */
object OnDeviceExits {
    /**
     * [shadeUsable] is false when Bastion's notifications are blocked, its exit channel is off, or
     * Knox hides the status bar.
     */
    fun available(comboOn: Boolean, shadeExitOn: Boolean, shadeUsable: Boolean): Set<OnDeviceExit> = buildSet {
        if (comboOn) add(OnDeviceExit.COMBO)
        if (shadeExitOn && shadeUsable) add(OnDeviceExit.SHADE)
    }

    /**
     * Single-app mode hides Bastion's screen behind the pinned app, so it needs one of them.
     * Multi-app mode keeps Bastion's home screen and its corner taps.
     */
    fun enough(mode: KioskMode, available: Set<OnDeviceExit>): Boolean =
        mode != KioskMode.SINGLE_APP || available.isNotEmpty()
}
