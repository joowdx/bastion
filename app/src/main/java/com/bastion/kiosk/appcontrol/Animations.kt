package com.bastion.kiosk.appcontrol

import com.bastion.kiosk.appcontrol.SecureSettings.Companion.ANIMATION_SCALES

/**
 * Animation scales at 0 during kiosk, and the earlier values back afterwards (FR-015). Only
 * `WRITE_SECURE_SETTINGS` is needed; no adb, no Wi-Fi (research R7).
 */
class Animations(private val settings: SecureSettings, private val records: RestrictionStore) {

    /** [off] true: save the earlier values once, then write 0. False: put them back. */
    suspend fun apply(off: Boolean) {
        if (!settings.canWrite()) return
        if (off) turnOff() else restore()
    }

    private suspend fun turnOff() {
        if (records.animationScales() == null) {
            val (window, transition, animator) = ANIMATION_SCALES.map(settings::get)
            records.setAnimationScales(AnimationScales(window, transition, animator))
        }
        ANIMATION_SCALES.forEach { settings.put(it, OFF) }
    }

    private suspend fun restore() {
        val saved = records.animationScales() ?: return
        val ok = ANIMATION_SCALES.zip(saved.asList()).all { (name, value) -> settings.put(name, value) }
        if (ok) records.setAnimationScales(null)
    }

    private companion object {
        const val OFF = "0"
    }
}
