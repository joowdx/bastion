package com.bastion.kiosk.ui.admin.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.BuildConfig
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.admin.PinConfirmDialog
import com.bastion.kiosk.ui.admin.UpdateUi
import com.bastion.kiosk.ui.components.ActionRow
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.GroupContent
import com.bastion.kiosk.ui.components.InfoRow
import com.bastion.kiosk.ui.components.PrimaryButton
import com.bastion.kiosk.ui.components.TextAction
import com.bastion.kiosk.ui.components.WarningRow
import com.bastion.kiosk.update.AppVersion
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/**
 * Version and updates (004 contracts/update-ui.md). While kiosk is on, or Bastion is not device
 * owner, only the version shows (004 FR-009a).
 */
@Composable
fun UpdatesPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    val update = ui.update
    var confirmInstall by rememberSaveable { mutableStateOf(false) }
    val busy = update.checking || update.progress != null
    val offered = update.latestVersion?.let(AppVersion::parse)
        ?.takeIf { AppVersion.isNewer(it, AppVersion.installed()) }

    BastionScaffold(title = AdminCategory.UPDATES.title, onBack = onBack) {
        Group(header = "This version") {
            InfoRow("Version", AppVersion.displayText())
        }
        Group(
            header = "Updates",
            footer = if (ui.manage) null else "Updates can be checked and installed while kiosk is off.",
        ) {
            if (!ui.manage) {
                InfoRow("Updates", if (ui.state.active) "Kiosk is on" else "Needs device owner")
                return@Group
            }
            if (offered != null) {
                GroupContent { UpdateNotice(offered, update.latestNotes.orEmpty()) }
                GroupContent { InstallArea(update, enabled = !busy, onInstall = { confirmInstall = true }) }
            }
            if (update.checking) {
                GroupContent {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Checking…", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            } else {
                ActionRow("Check for updates", actions::checkUpdates, enabled = !busy, summary = update.checkResult)
            }
            if (update.error != null && update.progress == null) {
                WarningRow(update.error)
                if (offered != null) ActionRow("Try again", { confirmInstall = true }, enabled = !busy)
            }
        }
    }

    if (confirmInstall && offered != null) PinConfirmDialog(
        title = "Install Bastion $offered?",
        text = "Bastion downloads the release, checks it and installs it. The admin screen reopens " +
            "when it is done. Settings and the PIN are kept.",
        confirmLabel = "Install",
        hasPin = ui.hasPin,
        verify = actions::verifyPin,
        onConfirmed = { confirmInstall = false; actions.install() },
        onDismiss = { confirmInstall = false },
    )
}

/** Install, or the install's progress in its place (T033). */
@Composable
private fun InstallArea(update: UpdateUi, enabled: Boolean, onInstall: () -> Unit) {
    val progress = update.progress
    if (progress == null) {
        PrimaryButton("Install", onInstall, Modifier.fillMaxWidth(), enabled = enabled)
        return
    }
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(progress, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        val percent = update.progressPercent
        if (percent != null) {
            LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

@Composable
private fun UpdateNotice(version: AppVersion, notes: String) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val lines = notes.lines()
    Column {
        Text("Version $version is available", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (notes.isNotBlank()) {
            Text(
                if (showAll) notes else lines.take(NOTE_LINES).joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!showAll && lines.size > NOTE_LINES) TextAction("Show all", { showAll = true })
        }
        if (!BuildConfig.OFFICIAL_RELEASE) {
            Text(
                "Installing replaces this development build with the signed release. Android will " +
                    "refuse it unless this device already runs a signed release.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private const val NOTE_LINES = 6

@DarkPreviews @Composable
private fun UpdatesPageDark() = PreviewTheme(true) { UpdatesPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun UpdatesPageLight() = PreviewTheme(false) { UpdatesPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
