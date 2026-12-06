package com.bastion.kiosk.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.bastion.kiosk.config.Hardening

/** Hardening toggles (FR-016b, research R7). Applied only while kiosk runs, except safe boot. */
@Composable
fun HardeningSection(h: Hardening, onChange: (Hardening) -> Unit) {
    Column {
        SectionTitle("Hardening")
        SwitchRow("Block safe mode boot", h.blockSafeBoot, { onChange(h.copy(blockSafeBoot = it)) },
            subtitle = "Stays on after kiosk stops while enabled")
        SwitchRow("Block factory reset", h.blockFactoryReset, { onChange(h.copy(blockFactoryReset = it)) })
        SwitchRow("Keep screen on", h.keepScreenOn, { onChange(h.copy(keepScreenOn = it)) },
            subtitle = "While plugged in, and while Bastion is in front")
        SwitchRow("Lock volume", h.lockVolume, { onChange(h.copy(lockVolume = it)) },
            subtitle = "The exit key combo still works")
        SwitchRow("Block USB file transfer", h.blockUsbTransfer, { onChange(h.copy(blockUsbTransfer = it)) })
        SwitchRow("Block app installs and removals", h.blockAppInstalls, { onChange(h.copy(blockAppInstalls = it)) })
        SwitchRow("Disable camera", h.disableCamera, { onChange(h.copy(disableCamera = it)) })
        SwitchRow("Block Wi-Fi and Bluetooth changes", h.blockWifiBluetoothChanges,
            { onChange(h.copy(blockWifiBluetoothChanges = it)) })
        SwitchRow("Grant kiosk apps' permissions", h.grantAppPermissions,
            { onChange(h.copy(grantAppPermissions = it)) },
            subtitle = "Allows everything the apps ask for, with no prompts; people can't turn it off")
    }
}
