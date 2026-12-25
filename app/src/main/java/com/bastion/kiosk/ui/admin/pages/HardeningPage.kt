package com.bastion.kiosk.ui.admin.pages

import androidx.compose.runtime.Composable
import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.admin.HomeAppControl
import com.bastion.kiosk.ui.admin.STOP_KIOSK_TO_CHANGE
import com.bastion.kiosk.ui.admin.rememberAppControlText
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.ActionRow
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.InfoRow
import com.bastion.kiosk.ui.components.WarningRow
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
    // Each switch changes only itself, on top of what is stored now.
    val set: ((Hardening) -> Hardening) -> Unit = { edit -> actions.change { it.copy(hardening = edit(it.hardening)) } }
    BastionScaffold(title = AdminCategory.HARDENING.title, onBack = onBack) {
        Group(
            header = "Device",
            footer = "Safe mode boot stays blocked after kiosk stops while this is on. The screen stays " +
                "on while plugged in, and while Bastion is in front.",
        ) {
            SwitchRow("Block safe mode boot", h.blockSafeBoot, { v -> set { it.copy(blockSafeBoot = v) } })
            SwitchRow("Block factory reset", h.blockFactoryReset, { v -> set { it.copy(blockFactoryReset = v) } })
            SwitchRow("Keep screen on", h.keepScreenOn, { v -> set { it.copy(keepScreenOn = v) } })
            SwitchRow("Disable camera", h.disableCamera, { v -> set { it.copy(disableCamera = v) } })
        }
        Group(header = "Inputs", footer = "With the volume locked, the exit key combo still works.") {
            SwitchRow("Lock volume", h.lockVolume, { v -> set { it.copy(lockVolume = v) } })
            SwitchRow("Block USB file transfer", h.blockUsbTransfer, { v -> set { it.copy(blockUsbTransfer = v) } })
            SwitchRow("Block Wi-Fi and Bluetooth changes", h.blockWifiBluetoothChanges, { v -> set { it.copy(blockWifiBluetoothChanges = v) } })
        }
        Group(
            header = "Apps",
            footer = "Granting permissions allows everything the kiosk apps ask for, with no prompts; " +
                "people can't turn it off.",
        ) {
            SwitchRow("Block app installs and removals", h.blockAppInstalls, { v -> set { it.copy(blockAppInstalls = v) } })
            SwitchRow("Grant kiosk apps' permissions", h.grantAppPermissions, { v -> set { it.copy(grantAppPermissions = v) } })
        }
        PerformanceGroup(ui, actions, h, set)
    }
}

/**
 * 006 quiet other apps and turn off animations, laid out per 008 contracts/admin-home-app-control.md
 * "Hardening page": short titles, the current value as the summary, the explanation in the footer.
 * Each switch can still be turned off when its setup is missing, so a setting is never stuck on.
 */
@Composable
private fun PerformanceGroup(ui: AdminUi, actions: AdminActions, h: Hardening, set: ((Hardening) -> Hardening) -> Unit) {
    val app = ui.appControl
    val setup = app.setup
    val text = rememberAppControlText()
    val reason = if (!setup.supported) "Needs Android 11 or later." else "Needs one-time setup."
    val warning = HomeAppControl.of(app.phase, app.status, ui.state.active, setup, h, text) as? HomeAppControl.Warning
    val setupNeeded = setup.supported &&
        (!setup.ready || app.status.failure?.let(AppControlText::needsSetup) == true)
    Group(
        header = "Performance",
        footer = "While kiosk runs, Bastion can close other apps and stop their background work, and turn " +
            "off animations for faster screen changes. Both are undone when kiosk stops. Bastion uses the " +
            "device's own Wireless debugging over Wi-Fi for this and turns it off again afterwards.",
    ) {
        if (warning != null) WarningRow(warning.text)
        SwitchRow(
            "Quiet other apps",
            h.quietOtherApps,
            { v -> set { it.copy(quietOtherApps = v) } },
            summary = text.quietSummary(app.status, app.phase, h.quietOtherApps),
            enabled = setup.ready || h.quietOtherApps,
            disabledReason = if (setup.ready) null else reason,
        )
        // Its steps are in Android Settings.
        if (setupNeeded) {
            ActionRow(
                "Set up app control",
                actions::openAppControlSetup,
                enabled = !ui.state.active,
                disabledReason = STOP_KIOSK_TO_CHANGE,
            )
        }
        if (app.failedLabels.isNotEmpty()) InfoRow("Couldn't handle", app.failedLabels.joinToString(", "))
        SwitchRow(
            "Turn off animations",
            h.noAnimations,
            { v -> set { it.copy(noAnimations = v) } },
            summary = if (h.noAnimations) "While kiosk runs" else null,
            enabled = setup.animationsReady || h.noAnimations,
            disabledReason = if (setup.animationsReady) null else reason,
        )
    }
}

@DarkPreviews @Composable
private fun HardeningPageDark() = PreviewTheme(true) { HardeningPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun HardeningPageLight() = PreviewTheme(false) { HardeningPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun HardeningPageFailedLight() = PreviewTheme(false) { HardeningPage(PreviewAdmin.runFailed, PreviewAdmin.actions) {} }
