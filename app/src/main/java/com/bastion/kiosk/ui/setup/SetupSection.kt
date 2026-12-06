package com.bastion.kiosk.ui.setup

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.auth.PinGate

const val PROVISION_COMMAND = "adb shell dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver"

/** Lets Bastion tell a crash of the pinned app from a normal close (001 FR-016a). */
const val GRANT_EXIT_INFO_COMMAND = "adb shell pm grant com.bastion.kiosk android.permission.DUMP"

/**
 * FR-002: shown until Bastion is device owner, so it is only composed when Bastion is not.
 * On Android 11+ it also offers setup without a computer (003 FR-001, research R8).
 */
@Composable
fun NotDeviceOwnerCard() {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Bastion is not the device owner", style = MaterialTheme.typography.titleMedium)
            Text(
                "Kiosk mode needs device owner rights. On a device with no accounts added, connect " +
                    "USB debugging and run:",
                Modifier.padding(vertical = 8.dp),
            )
            SelectionContainer { Text(PROVISION_COMMAND, fontFamily = FontFamily.Monospace) }
            Text(
                "Then, so Bastion can tell a crash of the kiosk app from a normal close:",
                Modifier.padding(vertical = 8.dp),
            )
            SelectionContainer { Text(GRANT_EXIT_INFO_COMMAND, fontFamily = FontFamily.Monospace) }
            if (Build.VERSION.SDK_INT >= 30) {
                Text("No computer? Bastion can use this device's Wireless debugging instead.", Modifier.padding(top = 12.dp))
                Button(
                    onClick = { context.startActivity(Intent(context, SelfProvisionActivity::class.java)) },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Set up without a computer") }
            }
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
