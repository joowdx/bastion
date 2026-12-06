package com.bastion.kiosk.boot

import com.bastion.kiosk.config.BootBehavior

enum class BootAction { START_KIOSK, STAY_OFF, OPEN_ADMIN }

/** What to do after boot (data-model.md BootAction). Pure. */
object BootDecider {
    fun decide(
        bootBehavior: BootBehavior,
        lastActive: Boolean,
        isDeviceOwner: Boolean,
        startable: Boolean,
    ): BootAction {
        if (!isDeviceOwner) return BootAction.STAY_OFF
        val wantsKiosk = when (bootBehavior) {
            BootBehavior.ALWAYS_KIOSK -> true
            BootBehavior.RESTORE_PREVIOUS -> lastActive
            BootBehavior.OFF -> false
        }
        return when {
            !wantsKiosk -> BootAction.STAY_OFF
            startable -> BootAction.START_KIOSK
            else -> BootAction.OPEN_ADMIN
        }
    }
}
