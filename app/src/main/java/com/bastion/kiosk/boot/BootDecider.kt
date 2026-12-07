package com.bastion.kiosk.boot

import com.bastion.kiosk.config.BootBehavior

enum class BootAction { START_KIOSK, STAY_OFF, OPEN_ADMIN }

/** What to do after boot (data-model.md BootAction). Pure. */
object BootDecider {
    /**
     * [scheduled] is kiosk hours' wish, non-null only while they are on; it replaces
     * [bootBehavior] (009 FR-018). A scheduled start that can't happen stays off: outside kiosk the
     * device is a normal tablet and needs no rescue (009 data-model.md BootDecider).
     */
    fun decide(
        bootBehavior: BootBehavior,
        lastActive: Boolean,
        isDeviceOwner: Boolean,
        startable: Boolean,
        scheduled: Boolean? = null,
    ): BootAction {
        if (!isDeviceOwner) return BootAction.STAY_OFF
        if (scheduled != null) {
            return if (scheduled && startable) BootAction.START_KIOSK else BootAction.STAY_OFF
        }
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
