package com.bastion.kiosk.ui.admin

import androidx.annotation.DrawableRes
import com.bastion.kiosk.R
import com.bastion.kiosk.config.Appearance
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.knox.KnoxStatus

/** The admin categories in display order (data-model.md AdminCategory). */
enum class AdminCategory(val title: String, @param:DrawableRes val icon: Int) {
    KIOSK("Kiosk", R.drawable.ic_cat_kiosk),
    DISPLAY("Display", R.drawable.ic_cat_display),
    STARTUP("Startup", R.drawable.ic_cat_startup),
    HARDENING("Hardening", R.drawable.ic_cat_hardening),
    TRANSFER("Backup & transfer", R.drawable.ic_cat_transfer),
    UPDATES("Updates", R.drawable.ic_cat_updates),
    KNOX("Samsung Knox", R.drawable.ic_cat_knox),
    ABOUT("About", R.drawable.ic_cat_about),
}

/**
 * What a category summary needs (data-model.md "SummaryInput → summary"). [installedVersion] is
 * null for a development build; [availableUpdate] is a newer release when one is known.
 */
data class SummaryInput(
    val config: KioskConfig,
    val installedVersion: String?,
    val availableUpdate: String?,
    val knoxStatus: KnoxStatus,
    /** The device's clock format, for kiosk hours times (009). */
    val is24Hour: Boolean = true,
    val appLabel: (String) -> String,
)

/** Pure category rules (research R7), unit-tested in AdminCategoriesTest. */
object AdminCategories {

    fun visible(knoxAvailable: Boolean): List<AdminCategory> =
        AdminCategory.entries.filter { it != AdminCategory.KNOX || knoxAvailable }

    fun summary(category: AdminCategory, input: SummaryInput): String {
        val c = input.config
        return when (category) {
            AdminCategory.KIOSK -> when (c.mode) {
                KioskMode.SINGLE_APP -> "Single app · " +
                    (c.allowedPackages.firstOrNull()?.let(input.appLabel) ?: "No app chosen")
                KioskMode.MULTI_APP -> "Multi-app · " + when (val n = c.allowedPackages.size) {
                    0 -> "No apps chosen"
                    1 -> "1 app"
                    else -> "$n apps"
                }
            }
            AdminCategory.DISPLAY -> appearanceLabel(c.appearance) + " · " + when {
                c.fullScreen -> "Full screen"
                c.statusBar -> "Status bar shown"
                else -> "Status bar hidden"
            }
            AdminCategory.STARTUP -> if (c.kioskHours.enabled) {
                "Kiosk hours · " + HoursText.summary(c.kioskHours, input.is24Hour)
            } else bootLabel(c.bootBehavior)
            AdminCategory.HARDENING -> hardeningFlags(c.hardening).let { f -> "${f.count { it }} of ${f.size} on" }
            AdminCategory.TRANSFER -> "Export or import settings"
            AdminCategory.UPDATES -> input.availableUpdate?.let { "Update available: $it" } ?: versionLabel(input)
            AdminCategory.KNOX -> knoxLabel(input.knoxStatus)
            AdminCategory.ABOUT -> versionLabel(input)
        }
    }

    /** The Updates row's marker dot (FR-012). */
    fun marker(category: AdminCategory, input: SummaryInput): Boolean =
        category == AdminCategory.UPDATES && input.availableUpdate != null

    fun appearanceLabel(a: Appearance) = when (a) {
        Appearance.SYSTEM -> "System"
        Appearance.LIGHT -> "Light"
        Appearance.DARK -> "Dark"
    }

    fun bootLabel(b: BootBehavior) = when (b) {
        BootBehavior.ALWAYS_KIOSK -> "Always start kiosk"
        BootBehavior.RESTORE_PREVIOUS -> "Restore previous state"
        BootBehavior.OFF -> "Start normally"
    }

    fun knoxLabel(s: KnoxStatus) = when (s) {
        KnoxStatus.UNAVAILABLE -> "Not available"
        KnoxStatus.NOT_ACTIVATED -> "No licence"
        KnoxStatus.ACTIVATING -> "Activating…"
        KnoxStatus.ACTIVE -> "Licence active"
        KnoxStatus.FAILED -> "Activation failed"
    }

    private fun versionLabel(input: SummaryInput) =
        input.installedVersion?.let { "Version $it" } ?: "Development build"

    private fun hardeningFlags(h: Hardening) = with(h) {
        listOf(
            blockSafeBoot, blockFactoryReset, keepScreenOn, lockVolume, blockUsbTransfer,
            blockAppInstalls, disableCamera, blockWifiBluetoothChanges, grantAppPermissions,
            quietOtherApps, noAnimations,
        )
    }
}
