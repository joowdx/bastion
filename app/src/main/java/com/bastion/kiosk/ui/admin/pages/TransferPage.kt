package com.bastion.kiosk.ui.admin.pages

import android.text.format.DateFormat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.bastion.kiosk.config.DecodeError
import com.bastion.kiosk.config.DecodeResult
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.admin.FORGOTTEN_PIN
import com.bastion.kiosk.ui.admin.ImportText
import com.bastion.kiosk.ui.admin.PinConfirmDialog
import com.bastion.kiosk.ui.admin.rememberAppLabels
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
    var confirmingExport by rememberSaveable { mutableStateOf(false) }
    BastionScaffold(title = AdminCategory.TRANSFER.title, onBack = onBack) {
        Group(
            header = "Configuration file",
            footer = "Save these settings and the PIN to a file, or load them from one.",
        ) {
            ActionRow("Export configuration", { if (ui.hasPin) confirmingExport = true else actions.export() })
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

    if (confirmingExport) PinConfirmDialog(
        title = "Export the configuration?",
        text = "The file will contain the PIN hash. Enter the current PIN to save it.",
        confirmLabel = "Export",
        hasPin = ui.hasPin,
        verify = actions::verifyPin,
        onConfirmed = { confirmingExport = false; actions.export() },
        onDismiss = { confirmingExport = false },
    )

    ui.pendingImport?.let { preview ->
        // Tied to this file, so the next one starts at its preview again.
        var confirmingPin by remember(preview) { mutableStateOf(false) }
        if (confirmingPin) PinConfirmDialog(
            title = "Replace the admin PIN?",
            text = "This file replaces the admin PIN. Enter the current PIN to import it. $FORGOTTEN_PIN",
            confirmLabel = "Import",
            hasPin = ui.hasPin,
            verify = actions::verifyPin,
            onConfirmed = actions::confirmImport,
            onDismiss = { confirmingPin = false },
        ) else BottomDialog(
            onDismiss = actions::cancelImport,
            title = "Import this configuration?",
            buttons = {
                DialogButton("Cancel", actions::cancelImport)
                DialogButton("Import", {
                    if (preview.needsCurrentPin(ui.hasPin)) confirmingPin = true else actions.confirmImport()
                })
            },
        ) { PreviewBody(preview, ui.knoxAvailable, ui.state.active) }
    }
}

@Composable
private fun PreviewBody(p: ImportPreview, knox: Boolean, active: Boolean) {
    val label = rememberAppLabels(p.config.allowedPackages)
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    ImportText.lines(p.config, knox, active, is24Hour, label).forEach {
        Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
    ImportText.warnings(p, label).forEach { Text(it, color = MaterialTheme.colorScheme.error) }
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
