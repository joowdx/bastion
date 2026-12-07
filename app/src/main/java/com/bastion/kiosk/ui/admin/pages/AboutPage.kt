package com.bastion.kiosk.ui.admin.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
import com.bastion.kiosk.ui.components.GroupContent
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
        val removing = ui.appControl.removingOwner
        if (ui.manage || ui.ownerMessage != null || removing) {
            Group(footer = "Kiosk mode stops working until Bastion is set up as device owner again.") {
                ui.ownerMessage?.let { WarningRow(it) }
                // 006: restoring quieted apps first, for up to 60 s (contracts/admin-ui.md).
                if (removing) RestoringApps()
                if (ui.manage) {
                    ActionRow(
                        "Remove Bastion as device owner", { confirmRemove = true },
                        destructive = true, enabled = !busy && !removing,
                    )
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
private fun RestoringApps() {
    GroupContent {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("Restoring apps…", style = MaterialTheme.typography.bodyLarge)
        }
    }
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
