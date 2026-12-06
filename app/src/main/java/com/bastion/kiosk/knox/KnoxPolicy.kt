package com.bastion.kiosk.knox

import com.bastion.kiosk.policy.KnoxPlan

/** data-model.md KnoxLicense.status */
enum class KnoxStatus { UNAVAILABLE, NOT_ACTIVATED, ACTIVATING, ACTIVE, FAILED }

/**
 * Samsung-only controls (research R9). Implemented by SamsungKnoxPolicy when the Knox SDK is
 * built in, otherwise by [NoKnoxPolicy].
 */
interface KnoxPolicy {
    /** False when the device is not Samsung, has no Knox, or the SDK is not built in. */
    fun isAvailable(): Boolean

    /** Activates the license; [onResult] gets (success, error message). */
    fun activateLicense(key: String, onResult: (Boolean, String?) -> Unit)

    /** Applies or clears Knox controls. Returns false if Knox refused (e.g. license lapsed). */
    fun apply(plan: KnoxPlan): Boolean

    /** Registers or removes long-press reports for both volume keys (FR-022). */
    fun setVolumeKeyReports(enabled: Boolean)
}

object NoKnoxPolicy : KnoxPolicy {
    override fun isAvailable() = false
    override fun activateLicense(key: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "Knox is not available on this device or build")
    override fun apply(plan: KnoxPlan) = true
    override fun setVolumeKeyReports(enabled: Boolean) = Unit
}
