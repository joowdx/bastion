package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.config.KnoxOptions

/**
 * What the import preview says (002 FR-009). Pure; ImportTextTest fails when a hardening or Knox
 * switch has no label here.
 */
object ImportText {

    /** The settings the file will apply. [active]: kiosk is on now. */
    fun lines(c: KioskConfig, knox: Boolean, active: Boolean, is24Hour: Boolean, label: (String) -> String): List<String> =
        listOfNotNull(
            "Mode: " + if (c.mode == KioskMode.SINGLE_APP) "Single app" else "Multiple apps",
            "Apps: " + orNone(c.allowedPackages.map(label)),
            "Full screen: ${onOff(c.fullScreen)}, status bar: ${onOff(c.statusBar)}",
            "Appearance: " + AdminCategories.appearanceLabel(c.appearance),
            "After a reboot: " + AdminCategories.bootLabel(c.bootBehavior).lowercase().let {
                if (c.kioskHours.enabled) "kiosk hours decide ($it when they are off)" else it
            },
            "Exit from the notification shade: ${onOff(c.shadeExit)}",
            "Kiosk hours: " + if (c.kioskHours.enabled) HoursText.summary(c.kioskHours, is24Hour) else "off",
            // Importing a file never starts or stops kiosk by itself.
            "Kiosk stays ${onOff(active)} until the next kiosk hours change.".takeIf { c.kioskHours.enabled },
            "Hardening on: " + orNone(hardeningOn(c.hardening)),
            ("Knox options on: " + orNone(knoxOn(c.knox))).takeIf { knox },
        )

    /** What the admin should notice before importing. */
    fun warnings(p: ImportPreview, label: (String) -> String): List<String> = listOfNotNull(
        "The admin PIN will be replaced by the PIN from this file.".takeIf { p.replacesPin },
        missing(p, label),
        "Kiosk mode cannot start until the app choice is fixed.".takeIf { !p.startable },
    )

    private fun missing(p: ImportPreview, label: (String) -> String): String? {
        if (p.missingApps.isEmpty()) return null
        val one = p.missingApps.size == 1
        val until = if (one) "until it is installed." else "until they are installed."
        // Multi-app kiosk starts without them.
        val effect = when {
            p.config.mode == KioskMode.SINGLE_APP -> "Kiosk shows only Bastion's locked screen"
            one -> "It won't show in kiosk"
            else -> "They won't show in kiosk"
        }
        return "Not installed on this device: ${p.missingApps.joinToString(transform = label)}. $effect $until"
    }

    /** The Hardening page's titles for the switches that are on. */
    fun hardeningOn(h: Hardening): List<String> = with(h) {
        listOfNotNull(
            "block safe mode boot".takeIf { blockSafeBoot },
            "block factory reset".takeIf { blockFactoryReset },
            "keep screen on".takeIf { keepScreenOn },
            "lock volume".takeIf { lockVolume },
            "block USB file transfer".takeIf { blockUsbTransfer },
            "block app installs and removals".takeIf { blockAppInstalls },
            "disable camera".takeIf { disableCamera },
            "block Wi-Fi and Bluetooth changes".takeIf { blockWifiBluetoothChanges },
            "grant kiosk apps' permissions".takeIf { grantAppPermissions },
            "quiet other apps".takeIf { quietOtherApps },
            "turn off animations".takeIf { noAnimations },
        )
    }

    /** The Knox page's titles for the switches that are on. */
    fun knoxOn(k: KnoxOptions): List<String> = with(k) {
        listOfNotNull(
            "hide system bars for every app".takeIf { hideSystemBars },
            "block split screen and pop-up view".takeIf { blockMultiWindow },
            "block edge panels and task manager".takeIf { blockEdgeAndTaskManager },
            "block power off".takeIf { blockPowerOff },
        )
    }

    private fun onOff(v: Boolean) = if (v) "on" else "off"

    private fun orNone(items: List<String>) = items.joinToString().ifEmpty { "none" }
}
