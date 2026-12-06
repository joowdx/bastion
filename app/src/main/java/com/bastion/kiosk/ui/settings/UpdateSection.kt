package com.bastion.kiosk.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.BuildConfig
import com.bastion.kiosk.R
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.update.AppVersion
import kotlinx.coroutines.launch
import java.util.Date

/** What the update part of the section shows (004 contracts/update-ui.md). */
data class UpdateUi(
    val latestVersion: String? = null,
    val latestNotes: String? = null,
    val checking: Boolean = false,
    val checkResult: String? = null,
    val progress: String? = null,
    val error: String? = null,
)

/**
 * Version, updates, licences and owner removal (004 contracts/update-ui.md). While kiosk is on
 * only the version line and licences show (FR-009a).
 */
@Composable
fun UpdateSection(
    kioskActive: Boolean,
    deviceOwner: Boolean,
    hasPin: Boolean,
    update: UpdateUi,
    ownerMessage: String?,
    verifyPin: suspend (String) -> PinGate.Result,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onRemoveOwner: () -> Unit,
) {
    var showLicences by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmInstall by remember { mutableStateOf(false) }
    val manage = !kioskActive && deviceOwner
    val busy = update.checking || update.progress != null
    val offered = update.latestVersion?.let(AppVersion::parse)
        ?.takeIf { AppVersion.isNewer(it, AppVersion.installed()) }

    Column {
        SectionTitle("About")
        Text(AppVersion.displayText())

        if (manage && offered != null) {
            Spacer(Modifier.height(8.dp))
            UpdateNotice(offered, update.latestNotes.orEmpty())
            Button(onClick = { confirmInstall = true }, enabled = !busy) { Text("Install") }
        }
        if (manage) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onCheck, enabled = !busy) { Text("Check for updates") }
                if (update.checking) {
                    Spacer(Modifier.width(12.dp))
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Checking…")
                }
            }
            update.checkResult?.let { Text(it) }
            update.progress?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            if (update.error != null && update.progress == null) {
                Text(update.error, color = MaterialTheme.colorScheme.error)
                if (offered != null) TextButton(onClick = { confirmInstall = true }, enabled = !busy) { Text("Try again") }
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { showLicences = true }) { Text("Open-source licences") }

        if (manage) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { confirmRemove = true },
                enabled = !busy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Remove Bastion as device owner") }
        }
        if (ownerMessage != null) Text(ownerMessage, color = MaterialTheme.colorScheme.error)
    }

    if (showLicences) LicencesDialog(onDismiss = { showLicences = false })

    if (confirmInstall && offered != null) PinConfirmDialog(
        title = "Install Bastion $offered?",
        text = "Bastion downloads the release, checks it and installs it. The admin screen reopens " +
            "when it is done. Settings and the PIN are kept.",
        confirmLabel = "Install",
        hasPin = hasPin,
        verify = verifyPin,
        onConfirmed = { confirmInstall = false; onInstall() },
        onDismiss = { confirmInstall = false },
    )

    if (confirmRemove) PinConfirmDialog(
        title = "Remove Bastion as device owner?",
        text = "Kiosk mode will stop working until Bastion is set up as device owner again. " +
            "Smart Switch and similar tools will work again.",
        confirmLabel = "Remove",
        destructive = true,
        hasPin = hasPin,
        verify = verifyPin,
        onConfirmed = { confirmRemove = false; onRemoveOwner() },
        onDismiss = { confirmRemove = false },
    )
}

@Composable
private fun UpdateNotice(version: AppVersion, notes: String) {
    var showAll by remember { mutableStateOf(false) }
    val lines = notes.lines()
    Text("Version $version is available", style = MaterialTheme.typography.titleSmall)
    if (notes.isNotBlank()) {
        Text(
            if (showAll) notes else lines.take(NOTE_LINES).joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
        )
        if (!showAll && lines.size > NOTE_LINES) TextButton(onClick = { showAll = true }) { Text("Show all") }
    }
    if (!BuildConfig.OFFICIAL_RELEASE) {
        Text(
            "Installing replaces this development build with the signed release. Android will " +
                "refuse it unless this device already runs a signed release.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val NOTE_LINES = 6

@Composable
private fun LicencesDialog(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val text = remember(resources) {
        resources.openRawResource(R.raw.licences).bufferedReader().use { it.readText() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open-source licences") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/**
 * Confirmation for Install and Remove (contracts/update-ui.md "PIN confirmation"). Asks for the
 * PIN only if one is set; [verify] runs it through [PinGate] with the stored attempt counter.
 * [onConfirmed] runs only on [PinGate.Result.Ok].
 */
@Composable
fun PinConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    hasPin: Boolean,
    verify: suspend (String) -> PinGate.Result,
    onConfirmed: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun confirm() {
        if (!hasPin) { onConfirmed(); return }
        if (!PinGate.isValidPin(pin)) { error = "Enter the admin PIN."; return }
        busy = true
        scope.launch {
            when (val r = verify(pin)) {
                PinGate.Result.Ok -> onConfirmed()
                is PinGate.Result.Wrong -> error = "Wrong PIN. ${r.remainingBeforeLockout} tries left."
                is PinGate.Result.LockedOut -> {
                    val at = android.text.format.DateFormat.getTimeFormat(context).format(Date(r.untilMillis))
                    error = "Too many wrong PINs. Try again at $at."
                }
            }
            pin = ""
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column {
                Text(text)
                if (hasPin) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { v -> pin = v.filter(Char::isDigit).take(8); error = null },
                        label = { Text("Admin PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = ::confirm,
                enabled = !busy,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}
