package com.bastion.kiosk.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.config.KnoxLicense
import com.bastion.kiosk.config.KnoxOptions
import com.bastion.kiosk.knox.KnoxStatus

/** Samsung Knox extras (US5, FR-020–023). Hidden controls stay inert until the license is active. */
@Composable
fun KnoxSection(
    available: Boolean,
    license: KnoxLicense,
    options: KnoxOptions,
    fullScreen: Boolean,
    onActivate: (String) -> Unit,
    onChange: (KnoxOptions) -> Unit,
) {
    Column {
        SectionTitle("Samsung Knox")
        if (!available) {
            Text("Not available on this device or build.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val status = when (license.status) {
            KnoxStatus.UNAVAILABLE -> "Not available"
            KnoxStatus.NOT_ACTIVATED -> "License not activated"
            KnoxStatus.ACTIVATING -> "Activating… (needs a network connection once)"
            KnoxStatus.ACTIVE -> "License active"
            KnoxStatus.FAILED -> "Activation failed: ${license.lastError ?: "unknown error"}"
        }
        Text(status)
        if (license.status != KnoxStatus.ACTIVE) {
            var key by remember { mutableStateOf("") }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it.trim() },
                    label = { Text("KPE license key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onActivate(key); key = "" },
                    enabled = key.isNotEmpty() && license.status != KnoxStatus.ACTIVATING,
                ) { Text("Activate") }
            }
        }
        val active = license.status == KnoxStatus.ACTIVE
        SwitchRow("Hide system bars for every app", options.hideSystemBars,
            { onChange(options.copy(hideSystemBars = it)) },
            subtitle = if (fullScreen) null else "Needs full screen on", enabled = active)
        SwitchRow("Block split screen and pop-up view", options.blockMultiWindow,
            { onChange(options.copy(blockMultiWindow = it)) }, enabled = active)
        SwitchRow("Block edge panels and task manager", options.blockEdgeAndTaskManager,
            { onChange(options.copy(blockEdgeAndTaskManager = it)) }, enabled = active)
        SwitchRow("Block power off", options.blockPowerOff,
            { onChange(options.copy(blockPowerOff = it)) },
            subtitle = "Power key, quick panel and power menu", enabled = active)
    }
}
