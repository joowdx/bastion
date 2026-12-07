package com.bastion.kiosk.ui.admin.pages

import androidx.compose.runtime.Composable
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.SwitchRow
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/**
 * The nine hardening switches in three groups (001 FR-016b, research R7). Applied only while
 * kiosk runs, except safe mode boot.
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
    }
}

@DarkPreviews @Composable
private fun HardeningPageDark() = PreviewTheme(true) { HardeningPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun HardeningPageLight() = PreviewTheme(false) { HardeningPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
