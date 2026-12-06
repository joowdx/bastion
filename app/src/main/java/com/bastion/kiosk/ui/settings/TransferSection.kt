package com.bastion.kiosk.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.DecodeError
import com.bastion.kiosk.config.DecodeResult
import com.bastion.kiosk.config.ImportPreview
import com.bastion.kiosk.config.KioskMode

/** Result line shown under the Export / Import buttons (FR-014). */
data class TransferMessage(val text: String, val isError: Boolean = false)

/** Export / Import buttons and the import preview dialog (002 US1–US3). */
@Composable
fun TransferSection(
    knox: Boolean,
    message: TransferMessage?,
    preview: ImportPreview?,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
) {
    Column {
        SectionTitle("Configuration file")
        Text(
            "Save these settings and the PIN to a file, or load them from one.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row {
            OutlinedButton(onClick = onExport) { Text("Export configuration") }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = onImport) { Text("Import configuration") }
        }
        if (message != null) {
            Text(
                message.text,
                color = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
    }

    if (preview != null) {
        AlertDialog(
            onDismissRequest = onCancelImport,
            title = { Text("Import this configuration?") },
            text = { PreviewBody(preview, knox) },
            confirmButton = { TextButton(onClick = onConfirmImport) { Text("Import") } },
            dismissButton = { TextButton(onClick = onCancelImport) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PreviewBody(p: ImportPreview, knox: Boolean) {
    val c = p.config
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("Mode: " + if (c.mode == KioskMode.SINGLE_APP) "Single app" else "Multiple apps")
        Text("Apps: " + c.allowedPackages.ifEmpty { listOf("none") }.joinToString())
        Text("Full screen: ${onOff(c.fullScreen)}, status bar: ${onOff(c.statusBar)}")
        Text("After a reboot: " + bootLabel(c.bootBehavior))
        Text("Hardening on: " + hardeningOn(p).ifEmpty { listOf("none") }.joinToString())
        if (knox) Text("Knox options on: " + knoxOn(p).ifEmpty { listOf("none") }.joinToString())
        Spacer(Modifier.height(8.dp))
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
}

private fun onOff(v: Boolean) = if (v) "on" else "off"

private fun bootLabel(b: BootBehavior) = when (b) {
    BootBehavior.ALWAYS_KIOSK -> "always start kiosk"
    BootBehavior.RESTORE_PREVIOUS -> "restore previous state"
    BootBehavior.OFF -> "start normally"
}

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

/** Plain-language messages from contracts/config-file.md (FR-008). */
fun DecodeResult.Error.message(): String = when (reason) {
    DecodeError.TOO_LARGE -> "This file is too large to be a Bastion configuration."
    DecodeError.NOT_BASTION -> "This is not a Bastion configuration file."
    DecodeError.NEWER_VERSION -> "This file needs a newer version of Bastion."
    DecodeError.BAD_VALUE -> "The setting “$key” has a value Bastion does not recognise."
    DecodeError.BAD_PIN -> "The PIN in this file is damaged or from an unsupported version."
}
