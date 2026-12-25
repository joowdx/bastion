package com.bastion.kiosk.config

/** What an import will do on this device (data-model.md ImportPreview). Pure. */
data class ImportPreview(
    val config: KioskConfig,
    val missingApps: List<String>,
    val replacesPin: Boolean,
    /** The app choice lets kiosk start, by the same check as KioskController.startProblems. */
    val startable: Boolean,
) {
    /** A PIN that is already set can only be replaced by someone who knows it. */
    fun needsCurrentPin(hasPin: Boolean): Boolean = replacesPin && hasPin

    companion object {
        fun of(bundle: ConfigBundle, self: String, isLaunchable: (String) -> Boolean): ImportPreview =
            ImportPreview(
                config = bundle.config,
                missingApps = bundle.config.cleanPackages(self).filterNot(isLaunchable),
                replacesPin = bundle.pin != null,
                startable = bundle.config.hasRequiredApps(self),
            )
    }
}
