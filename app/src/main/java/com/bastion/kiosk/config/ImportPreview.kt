package com.bastion.kiosk.config

/** What an import will do on this device (data-model.md ImportPreview). Pure. */
data class ImportPreview(
    val config: KioskConfig,
    val missingApps: List<String>,
    val replacesPin: Boolean,
    val startable: Boolean,
) {
    companion object {
        fun of(bundle: ConfigBundle, self: String, isLaunchable: (String) -> Boolean): ImportPreview {
            val missing = bundle.config.cleanPackages(self).filterNot(isLaunchable)
            return ImportPreview(
                config = bundle.config,
                missingApps = missing,
                replacesPin = bundle.pin != null,
                startable = bundle.config.hasRequiredApps(self) && missing.isEmpty(),
            )
        }
    }
}
