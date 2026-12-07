package com.bastion.kiosk.ui.admin.pages

import androidx.compose.runtime.Composable
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.ActionRow
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.SwitchRow
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/**
 * The eleven hardening switches in four groups (001 FR-016b, research R7; 006 contracts/admin-ui.md).
 * Applied only while kiosk runs, except safe mode boot.
 */
@Composable
fun HardeningPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    val h = ui.config.hardening
    val set: (Hardening) -> Unit = { n -> actions.change { it.copy(hardening = n) } }
    BastionScaffold(title = AdminCategory.HARDENING.title, onBack = onBack) {
        Group(
            header = "Device",
            footer = "Safe mode boot stays blocked after kiosk stops while this is on. The screen stays " +
                "on while plugged in, and while Bastion is in front.",
        ) {
            SwitchRow("Block safe mode boot", h.blockSafeBoot, { set(h.copy(blockSafeBoot = it)) })
            SwitchRow("Block factory reset", h.blockFactoryReset, { set(h.copy(blockFactoryReset = it)) })
            SwitchRow("Keep screen on", h.keepScreenOn, { set(h.copy(keepScreenOn = it)) })
            SwitchRow("Disable camera", h.disableCamera, { set(h.copy(disableCamera = it)) })
        }
        Group(header = "Inputs", footer = "With the volume locked, the exit key combo still works.") {
            SwitchRow("Lock volume", h.lockVolume, { set(h.copy(lockVolume = it)) })
            SwitchRow("Block USB file transfer", h.blockUsbTransfer, { set(h.copy(blockUsbTransfer = it)) })
            SwitchRow("Block Wi-Fi and Bluetooth changes", h.blockWifiBluetoothChanges, { set(h.copy(blockWifiBluetoothChanges = it)) })
        }
        Group(
            header = "Apps",
            footer = "Granting permissions allows everything the kiosk apps ask for, with no prompts; " +
                "people can't turn it off.",
        ) {
            SwitchRow("Block app installs and removals", h.blockAppInstalls, { set(h.copy(blockAppInstalls = it)) })
            SwitchRow("Grant kiosk apps' permissions", h.grantAppPermissions, { set(h.copy(grantAppPermissions = it)) })
        }
        PerformanceGroup(ui, actions, h, set)
    }
}

/**
 * 006: quiet other apps and turn off animations. Each switch can still be turned off when its
 * setup is missing, so a setting is never stuck on.
 */
@Composable
private fun PerformanceGroup(ui: AdminUi, actions: AdminActions, h: Hardening, set: (Hardening) -> Unit) {
    val setup = ui.appControl.setup
    val reason = if (!setup.supported) "Needs Android 11 or later." else "Needs one-time setup."
    Group(
        header = "Performance",
        footer = "Bastion uses the device's own Wireless debugging over Wi-Fi to do this, and turns it " +
            "off again afterwards.",
    ) {
        SwitchRow(
            "Quiet other apps during kiosk",
            h.quietOtherApps,
            { set(h.copy(quietOtherApps = it)) },
            summary = "Closes other apps and stops their background work while kiosk is on. " +
                "Undone when kiosk stops.",
            enabled = setup.ready || h.quietOtherApps,
            disabledReason = if (setup.ready) null else reason,
        )
        SwitchRow(
            "Turn off animations during kiosk",
            h.noAnimations,
            { set(h.copy(noAnimations = it)) },
            summary = "Faster screen changes on slow tablets.",
            enabled = setup.animationsReady || h.noAnimations,
            disabledReason = if (setup.animationsReady) null else reason,
        )
        if (setup.supported && !setup.ready) {
            ActionRow("Set up app control", actions::openAppControlSetup)
        }
    }
}

@DarkPreviews @Composable
private fun HardeningPageDark() = PreviewTheme(true) { HardeningPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun HardeningPageLight() = PreviewTheme(false) { HardeningPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
