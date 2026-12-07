package com.bastion.kiosk.ui.admin.pages

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontFamily
import com.bastion.kiosk.R
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.admin.PinConfirmDialog
import com.bastion.kiosk.ui.components.ActionRow
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.CenterDialog
import com.bastion.kiosk.ui.components.DialogButton
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.InfoRow
import com.bastion.kiosk.ui.components.WarningRow
import com.bastion.kiosk.update.AppVersion
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/** Version, licences and owner removal (004 contracts/update-ui.md; FR-010). */
@Composable
fun AboutPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    var showLicences by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val busy = ui.update.checking || ui.update.progress != null

    BastionScaffold(title = AdminCategory.ABOUT.title, onBack = onBack) {
        Group(header = "Bastion") {
            InfoRow("Version", AppVersion.displayText())
            ActionRow("Open-source licences", { showLicences = true })
        }
        if (ui.manage || ui.ownerMessage != null) {
            Group(footer = "Kiosk mode stops working until Bastion is set up as device owner again.") {
                ui.ownerMessage?.let { WarningRow(it) }
                if (ui.manage) {
                    ActionRow("Remove Bastion as device owner", { confirmRemove = true }, destructive = true, enabled = !busy)
                }
            }
        }
    }

    if (showLicences) LicencesDialog(onDismiss = { showLicences = false })

    if (confirmRemove) PinConfirmDialog(
        title = "Remove Bastion as device owner?",
        text = "Kiosk mode will stop working until Bastion is set up as device owner again. " +
            "Smart Switch and similar tools will work again.",
        confirmLabel = "Remove",
        destructive = true,
        hasPin = ui.hasPin,
        verify = actions::verifyPin,
        onConfirmed = { confirmRemove = false; actions.removeOwner() },
        onDismiss = { confirmRemove = false },
    )
}

@Composable
private fun LicencesDialog(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val text = remember(resources) {
        resources.openRawResource(R.raw.licences).bufferedReader().use { it.readText() }
    }
    CenterDialog(
        onDismiss = onDismiss,
        title = "Open-source licences",
        buttons = { DialogButton("Close", onDismiss) },
    ) {
        Text(
            text,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@DarkPreviews @Composable
private fun AboutPageDark() = PreviewTheme(true) { AboutPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun AboutPageLight() = PreviewTheme(false) { AboutPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
