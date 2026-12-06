package com.bastion.kiosk.ui.setup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.auth.PinGate

const val PROVISION_COMMAND = "adb shell dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver"

/** FR-002: shown until Bastion is device owner. */
@Composable
fun NotDeviceOwnerCard() {
    Card(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Bastion is not the device owner", style = MaterialTheme.typography.titleMedium)
            Text(
                "Kiosk mode needs device owner rights. On a device with no accounts added, connect " +
                    "USB debugging and run:",
                Modifier.padding(vertical = 8.dp),
            )
            SelectionContainer { Text(PROVISION_COMMAND, fontFamily = FontFamily.Monospace) }
        }
    }
}

/** Setup checklist: PIN, apps, exit key combo service (FR-008a). */
@Composable
fun SetupChecklist(
    hasPin: Boolean,
    hasApps: Boolean,
    comboNeeded: Boolean,
    comboOn: Boolean,
    onSetPin: (String) -> Unit,
    onOpenAccessibility: () -> Unit,
) {
    var pinDialog by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 16.dp)) {
        CheckRow(hasPin, if (hasPin) "Admin PIN set" else "Set an admin PIN") {
            OutlinedButton(onClick = { pinDialog = true }) { Text(if (hasPin) "Change" else "Set PIN") }
        }
        CheckRow(hasApps, if (hasApps) "Apps chosen" else "Choose the kiosk app(s) below")
        if (comboNeeded) {
            CheckRow(comboOn, if (comboOn) "Exit key combo on" else "Turn on the exit key combo (Vol+ and Vol− for 3 s)") {
                if (!comboOn) OutlinedButton(onClick = onOpenAccessibility) { Text("Open settings") }
            }
        }
    }
    if (pinDialog) {
        PinDialog(onDismiss = { pinDialog = false }, onSave = { pinDialog = false; onSetPin(it) })
    }
}

@Composable
private fun CheckRow(done: Boolean, text: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (done) "✓" else "•", color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.weight(1f))
        action()
    }
}

@Composable
private fun PinDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = PinGate.isValidPin(pin) && pin == confirm
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Admin PIN") },
        text = {
            Column {
                Text("4 to 8 digits.")
                listOf("PIN" to pin, "Repeat PIN" to confirm).forEachIndexed { i, (label, value) ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { v ->
                            val digits = v.filter(Char::isDigit).take(8)
                            if (i == 0) pin = digits else confirm = digits
                        },
                        label = { Text(label) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(pin) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
