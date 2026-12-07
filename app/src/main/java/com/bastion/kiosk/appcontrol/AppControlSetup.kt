package com.bastion.kiosk.appcontrol

/**
 * Whether app control can run (data-model.md AppControlSetup). Derived each time, never stored.
 * Android 9–10 has no Wireless debugging, so it never counts as ready there (plan Target Platform).
 */
data class AppControlSetup(
    val canWriteSecureSettings: Boolean,
    val hasKey: Boolean,
    val needsRepair: Boolean,
    val supported: Boolean = true,
) {
    val ready: Boolean get() = supported && canWriteSecureSettings && hasKey && !needsRepair

    /** Animations need only the permission (data-model.md Hardening.noAnimations). */
    val animationsReady: Boolean get() = canWriteSecureSettings

    companion object {
        const val MIN_SDK = 30

        fun derive(sdk: Int, canWrite: Boolean, hasKey: Boolean, failure: RunFailure?) = AppControlSetup(
            canWriteSecureSettings = canWrite,
            hasKey = hasKey,
            needsRepair = failure == RunFailure.UNAUTHORISED,
            supported = sdk >= MIN_SDK,
        )

        val NOT_READY = AppControlSetup(canWriteSecureSettings = false, hasKey = false, needsRepair = false)
    }
}
