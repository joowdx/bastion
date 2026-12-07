package com.bastion.kiosk.ui.admin.pages

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.bastion.kiosk.config.DecodeError
import com.bastion.kiosk.config.DecodeResult
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategories
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.components.ActionRow
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.BottomDialog
import com.bastion.kiosk.ui.components.DialogButton
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.GroupContent
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/** Export and import of the configuration file (002 US1–US3; contracts/admin-navigation.md). */
@Composable
fun TransferPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    BastionScaffold(title = AdminCategory.TRANSFER.title, onBack = onBack) {
        Group(
            header = "Configuration file",
            footer = "Save these settings and the PIN to a file, or load them from one.",
        ) {
            ActionRow("Export configuration", actions::export)
            ActionRow("Import configuration", actions::import)
            ui.transferMessage?.let { m ->
                GroupContent {
                    Text(
                        m.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (m.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
    }

    ui.pendingImport?.let { preview ->
        BottomDialog(
            onDismiss = actions::cancelImport,
            title = "Import this configuration?",
            buttons = {
                DialogButton("Cancel", actions::cancelImport)
                DialogButton("Import", actions::confirmImport)
            },
        ) { PreviewBody(preview, ui.knoxAvailable) }
    }
}

@Composable
private fun PreviewBody(p: ImportPreview, knox: Boolean) {
    val c = p.config
    @Composable fun line(text: String) =
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    line("Mode: " + if (c.mode == KioskMode.SINGLE_APP) "Single app" else "Multiple apps")
    line("Apps: " + c.allowedPackages.ifEmpty { listOf("none") }.joinToString())
    line("Full screen: ${onOff(c.fullScreen)}, status bar: ${onOff(c.statusBar)}")
    line("Appearance: " + AdminCategories.appearanceLabel(c.appearance))
    line("After a reboot: " + AdminCategories.bootLabel(c.bootBehavior).lowercase())
    line("Exit from the notification shade: ${onOff(c.shadeExit)}")
    line("Kiosk hours: ${onOff(c.kioskHours.enabled)}")
    line("Hardening on: " + hardeningOn(p).ifEmpty { listOf("none") }.joinToString())
    if (knox) line("Knox options on: " + knoxOn(p).ifEmpty { listOf("none") }.joinToString())
    if (p.replacesPin) {
        Text("The admin PIN will be replaced by the PIN from this file.", color = MaterialTheme.colorScheme.error)
    }
    if (p.missingApps.isNotEmpty()) {
        Text(
            "Not installed on this device: ${p.missingApps.joinToString()}. " +
                "Kiosk mode cannot start until they are installed.",
            color = MaterialTheme.colorScheme.error,
        )
    } else if (!p.startable) {
        Text("Kiosk mode cannot start until the app choice is fixed.", color = MaterialTheme.colorScheme.error)
    }
}

private fun onOff(v: Boolean) = if (v) "on" else "off"

private fun hardeningOn(p: ImportPreview): List<String> = with(p.config.hardening) {
    listOfNotNull(
        "block safe boot".takeIf { blockSafeBoot },
        "block factory reset".takeIf { blockFactoryReset },
        "keep screen on".takeIf { keepScreenOn },
        "lock volume".takeIf { lockVolume },
        "block USB transfer".takeIf { blockUsbTransfer },
        "block app installs".takeIf { blockAppInstalls },
        "disable camera".takeIf { disableCamera },
        "block Wi-Fi/Bluetooth changes".takeIf { blockWifiBluetoothChanges },
        "grant app permissions".takeIf { grantAppPermissions },
    )
}

private fun knoxOn(p: ImportPreview): List<String> = with(p.config.knox) {
    listOfNotNull(
        "hide system bars".takeIf { hideSystemBars },
        "block multi-window".takeIf { blockMultiWindow },
        "block Edge panel and task manager".takeIf { blockEdgeAndTaskManager },
        "block power off".takeIf { blockPowerOff },
    )
}

/** Plain-language messages from 002 contracts/config-file.md (FR-008). */
fun DecodeResult.Error.message(): String = when (reason) {
    DecodeError.TOO_LARGE -> "This file is too large to be a Bastion configuration."
    DecodeError.NOT_BASTION -> "This is not a Bastion configuration file."
    DecodeError.NEWER_VERSION -> "This file needs a newer version of Bastion."
    DecodeError.BAD_VALUE -> "The setting “$key” has a value Bastion does not recognise."
    DecodeError.BAD_PIN -> "The PIN in this file is damaged or from an unsupported version."
}

@DarkPreviews @Composable
private fun TransferPageDark() = PreviewTheme(true) { TransferPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun TransferPageLight() = PreviewTheme(false) { TransferPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
