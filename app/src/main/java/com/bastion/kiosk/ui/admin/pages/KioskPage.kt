package com.bastion.kiosk.ui.admin.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.admin.rememberAppLabels
import com.bastion.kiosk.ui.apps.AppPickerDialog
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.NavRow
import com.bastion.kiosk.ui.components.RadioRow
import com.bastion.kiosk.ui.components.StatusRow
import com.bastion.kiosk.ui.setup.PinDialog
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/** Mode, apps and the exit routes (contracts/admin-navigation.md row "Kiosk"). */
@Composable
fun KioskPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    val config = ui.config
    val single = config.mode == KioskMode.SINGLE_APP
    var picking by rememberSaveable { mutableStateOf(false) }
    var settingPin by rememberSaveable { mutableStateOf(false) }
    val label = rememberAppLabels(config.allowedPackages)

    BastionScaffold(title = AdminCategory.KIOSK.title, onBack = onBack) {
        Group(header = "Mode") {
            RadioRow(
                "Single app", single,
                onClick = { actions.change { it.copy(mode = KioskMode.SINGLE_APP, allowedPackages = it.allowedPackages.take(1)) } },
                summary = "One app fills the screen and relaunches if it closes",
            )
            RadioRow(
                "Multiple apps", !single,
                onClick = { actions.change { it.copy(mode = KioskMode.MULTI_APP) } },
                summary = "A home screen shows only the allowed apps",
            )
        }
        Group(header = "Apps") {
            NavRow(
                title = if (single) "Pinned app" else "Allowed apps",
                summary = config.allowedPackages.map(label).joinToString().ifEmpty { if (single) "No app chosen" else "No apps chosen" },
                onClick = { picking = true },
            )
        }
        Group(header = "Exit") {
            StatusRow(
                title = "Admin PIN",
                summary = if (ui.hasPin) "Set" else "Not set",
                done = ui.hasPin,
                actionLabel = if (ui.hasPin) "Change" else "Set PIN",
                onAction = { settingPin = true },
            )
            if (single) {
                StatusRow(
                    title = "Exit key combo",
                    summary = (if (ui.comboOn) "On" else "Off") + " · Vol+ and Vol− for 3 s",
                    done = ui.comboOn,
                    actionLabel = "Open settings",
                    onAction = actions::openAccessibility,
                )
            }
        }
    }

    if (picking) {
        AppPickerDialog(
            multiSelect = !single,
            selected = config.allowedPackages,
            onDismiss = { picking = false },
            onConfirm = { apps ->
                picking = false
                actions.change { it.copy(allowedPackages = apps) }
            },
        )
    }
    if (settingPin) {
        PinDialog(onDismiss = { settingPin = false }, onSave = { settingPin = false; actions.setPin(it) })
    }
}

@DarkPreviews @Composable
private fun KioskPageDark() = PreviewTheme(true) { KioskPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun KioskPageLight() = PreviewTheme(false) { KioskPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
