package com.bastion.kiosk.ui.admin

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bastion.kiosk.auth.PinGate
import com.bastion.kiosk.auth.PinText
import com.bastion.kiosk.ui.components.BottomDialog
import com.bastion.kiosk.ui.components.DialogButton
import kotlinx.coroutines.launch
import java.util.Date

/** For dialogs that replace the PIN: the way out when it is forgotten (001 FR-018, README "Recovery"). */
const val FORGOTTEN_PIN = "If you forgot it, a computer can clear it over adb, which also stops kiosk. " +
    "See Recovery in Bastion's README."

/**
 * Confirmation with the current PIN (004 contracts/update-ui.md "PIN confirmation"). Asks for
 * the PIN only if one is set; [verify] runs it through [PinGate] with the stored attempt counter.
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
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var pin by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun confirm() {
        if (!hasPin) { onConfirmed(); return }
        if (!PinGate.isValidPin(pin)) { error = "Enter the admin PIN."; return }
        busy = true
        scope.launch {
            try {
                when (val r = verify(pin)) {
                    // Left while it was checked: whoever opens Bastion next must not get what it confirms.
                    PinGate.Result.Ok ->
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onConfirmed() else onDismiss()
                    is PinGate.Result.Wrong -> error = PinText.wrong(r.remainingBeforeLockout)
                    is PinGate.Result.LockedOut -> {
                        val at = android.text.format.DateFormat.getTimeFormat(context).format(Date(r.untilMillis))
                        error = "Too many wrong PINs. Try again at $at."
                    }
                }
            } finally {
                pin = ""
                busy = false
            }
        }
    }

    BottomDialog(
        onDismiss = { if (!busy) onDismiss() },
        title = title,
        buttons = {
            DialogButton("Cancel", onDismiss, enabled = !busy)
            DialogButton(confirmLabel, ::confirm, enabled = !busy, destructive = destructive)
        },
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        if (hasPin) {
            OutlinedTextField(
                value = pin,
                onValueChange = { v -> pin = v.filter(Char::isDigit).take(8); error = null },
                label = { Text("Admin PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
