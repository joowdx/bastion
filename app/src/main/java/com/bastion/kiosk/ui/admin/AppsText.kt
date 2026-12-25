package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode

/** Plain words for the chosen apps. Pure; unit-tested in AppsTextTest. */
object AppsText {
    /** The app row's value: "Menu, Payments (not installed)". */
    fun summary(config: KioskConfig, missing: List<String>, label: (String) -> String): String =
        config.allowedPackages.joinToString { label(it) + if (it in missing) " (not installed)" else "" }
            .ifEmpty { if (config.mode == KioskMode.SINGLE_APP) "No app chosen" else "No apps chosen" }

    /** The admin home's warning, or null when every chosen app is installed. */
    fun missingWarning(missing: List<String>, label: (String) -> String): String? = when (missing.size) {
        0 -> null
        1 -> "${label(missing.single())} isn't installed"
        else -> "${missing.size} kiosk apps aren't installed"
    }
}

/** Single-app mode keeps the first app of the list. */
fun KioskConfig.toSingleApp(): KioskConfig =
    copy(mode = KioskMode.SINGLE_APP, allowedPackages = allowedPackages.take(1))

/** The app [toSingleApp] keeps when it drops others, so the admin is asked first; null when none are lost. */
fun KioskConfig.keptAppIfOthersLost(): String? = allowedPackages.takeIf { it.size > 1 }?.first()
