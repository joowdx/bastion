package com.bastion.kiosk.ui.admin.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.bastion.kiosk.config.KnoxOptions
import com.bastion.kiosk.knox.KnoxStatus
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.GroupContent
import com.bastion.kiosk.ui.components.InfoRow
import com.bastion.kiosk.ui.components.SwitchRow
import com.bastion.kiosk.ui.components.TonalButton
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/**
 * Samsung Knox extras (001 US5, FR-020–023). Only reachable when Knox is available; the switches
 * stay inert until the licence is active.
 */
@Composable
fun KnoxPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    val license = ui.knox
    val options = ui.config.knox
    // Each switch changes only itself, on top of what is stored now.
    val set: ((KnoxOptions) -> KnoxOptions) -> Unit = { edit -> actions.change { it.copy(knox = edit(it.knox)) } }
    val active = license.status == KnoxStatus.ACTIVE
    val status = when (license.status) {
        KnoxStatus.UNAVAILABLE -> "Not available"
        KnoxStatus.NOT_ACTIVATED -> "License not activated"
        KnoxStatus.ACTIVATING -> "Activating… (needs a network connection once)"
        KnoxStatus.ACTIVE -> "License active"
        KnoxStatus.FAILED -> "Activation failed: ${license.lastError ?: "unknown error"}"
    }
    val inactive = "Needs an active licence"

    BastionScaffold(title = AdminCategory.KNOX.title, onBack = onBack) {
        Group(header = "Licence") {
            InfoRow(
                "Status", status,
                valueColor = when (license.status) {
                    KnoxStatus.ACTIVE -> MaterialTheme.colorScheme.primary
                    KnoxStatus.FAILED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (!active) {
                var key by rememberSaveable { mutableStateOf("") }
                GroupContent {
                    Column {
                        OutlinedTextField(
                            value = key,
                            onValueChange = { key = it.trim() },
                            label = { Text("KPE license key") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TonalButton(
                            "Activate",
                            { actions.activateKnox(key); key = "" },
                            Modifier.padding(top = 12.dp),
                            // Also while activating: an answer that never came must not block a retry.
                            enabled = key.isNotEmpty(),
                        )
                    }
                }
            }
        }
        Group(header = "Options") {
            SwitchRow(
                "Hide system bars for every app", options.hideSystemBars,
                { v -> set { it.copy(hideSystemBars = v) } },
                summary = if (ui.config.fullScreen) null else "Needs full screen on",
                enabled = active, disabledReason = inactive,
            )
            SwitchRow(
                "Block split screen and pop-up view", options.blockMultiWindow,
                { v -> set { it.copy(blockMultiWindow = v) } },
                enabled = active, disabledReason = inactive,
            )
            SwitchRow(
                "Block edge panels and task manager", options.blockEdgeAndTaskManager,
                { v -> set { it.copy(blockEdgeAndTaskManager = v) } },
                enabled = active, disabledReason = inactive,
            )
            SwitchRow(
                "Block power off", options.blockPowerOff,
                { v -> set { it.copy(blockPowerOff = v) } },
                summary = "Power key, quick panel and power menu",
                enabled = active, disabledReason = inactive,
            )
        }
    }
}

@DarkPreviews @Composable
private fun KnoxPageDark() = PreviewTheme(true) { KnoxPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun KnoxPageLight() = PreviewTheme(false) { KnoxPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
