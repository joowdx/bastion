package com.bastion.kiosk.ui.setup

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.ui.components.BottomDialog
import com.bastion.kiosk.ui.components.DialogButton
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.GroupContent
import com.bastion.kiosk.ui.components.PrimaryButton
import com.bastion.kiosk.ui.components.StatusRow
import com.bastion.kiosk.ui.theme.BastionShapes

const val PROVISION_COMMAND = "adb shell dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver"

/** Lets Bastion tell a crash of the pinned app from a normal close (001 FR-016a). */
const val GRANT_EXIT_INFO_COMMAND = "adb shell pm grant com.bastion.kiosk android.permission.DUMP"

/**
 * FR-002: shown until Bastion is device owner, so it is only composed when Bastion is not.
 * On Android 11+ it also offers setup without a computer (003 FR-001, research R8).
 */
@Composable
fun NotDeviceOwnerCard(onSelfProvision: () -> Unit) {
    Group(header = "Set up Bastion") {
        GroupContent {
            Column {
                Text(
                    "Bastion is not the device owner",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Body(
                    "Kiosk mode needs device owner rights. On a device with no accounts added, connect " +
                        "USB debugging and run:",
                )
                Command(PROVISION_COMMAND)
                Body("Then, so Bastion can tell a crash of the kiosk app from a normal close:")
                Command(GRANT_EXIT_INFO_COMMAND)
                if (Build.VERSION.SDK_INT >= 30) {
                    Body("No computer? Bastion can use this device's Wireless debugging instead.")
                    PrimaryButton(
                        "Set up without a computer",
                        onSelfProvision,
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Body(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
    )
}

@Composable
private fun Command(text: String) {
    SelectionContainer(
        Modifier
            .fillMaxWidth()
            .clip(BastionShapes.IconContainer)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
    ) {
        Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * The unfinished setup items (FR-008a): admin PIN and, in single-app mode, an on-device exit: the
 * exit key combo or Exit from the notification shade (009 FR-008). Shown on the admin home only
 * while one is not done; each row opens Kiosk → Exit (contracts/admin-navigation.md).
 * [shadeOn]: the shade exit is turned on and usable.
 */
@Composable
fun SetupChecklist(
    hasPin: Boolean,
    comboNeeded: Boolean,
    comboOn: Boolean,
    onOpenExit: () -> Unit,
    onOpenAccessibility: (() -> Unit)?,
    shadeOn: Boolean = false,
) {
    Group(header = "Finish setup") {
        StatusRow(
            title = if (hasPin) "Admin PIN set" else "Set an admin PIN",
            done = hasPin,
            onClick = onOpenExit,
        )
        if (comboNeeded) {
            val done = comboOn || shadeOn
            StatusRow(
                title = when {
                    comboOn -> "Exit key combo on"
                    shadeOn -> "Exit from the notification shade on"
                    else -> "Turn on the exit key combo or Exit from the notification shade"
                },
                summary = when {
                    comboOn -> "Vol+ and Vol− for 3 s"
                    shadeOn -> "Swipe down and tap Exit kiosk"
                    else -> null
                },
                done = done,
                actionLabel = if (done) null else "Open settings",
                onAction = onOpenAccessibility,
                onClick = onOpenExit,
            )
        }
    }
}

/** Sets or changes the admin PIN: 4 to 8 digits, typed twice. Typed digits survive rotation. */
@Composable
fun PinDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    val valid = PinGate.isValidPin(pin) && pin == confirm
    BottomDialog(
        onDismiss = onDismiss,
        title = "Admin PIN",
        buttons = {
            DialogButton("Cancel", onDismiss)
            DialogButton("Save", { onSave(pin) }, enabled = valid)
        },
    ) {
        Text("4 to 8 digits.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (pin.isNotEmpty() && confirm.length >= pin.length && pin != confirm) {
            Text("The PINs don't match.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
