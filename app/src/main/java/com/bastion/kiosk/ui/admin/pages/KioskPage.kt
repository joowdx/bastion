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
import com.bastion.kiosk.ui.admin.ShadeBlock
import com.bastion.kiosk.ui.admin.message
import com.bastion.kiosk.ui.admin.rememberAppLabels
import com.bastion.kiosk.ui.apps.AppPickerDialog
import com.bastion.kiosk.ui.components.ActionRow
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.NavRow
import com.bastion.kiosk.ui.components.RadioRow
import com.bastion.kiosk.ui.components.StatusRow
import com.bastion.kiosk.ui.components.SwitchRow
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
        Group(header = "Exit", footer = if (config.shadeExit) SHADE_EXIT_FOOTER else null) {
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
            // 009: shown in both modes; the summary is only the value, the footer explains it.
            val block = ui.shadeBlock
            SwitchRow(
                "Exit from the notification shade",
                config.shadeExit,
                { v ->
                    actions.change { it.copy(shadeExit = v) }
                    if (v) actions.allowNotifications(openSettings = false) // research R3
                },
                summary = when {
                    !config.shadeExit -> "Off"
                    block != null -> block.message()
                    else -> "On"
                },
            )
            if (config.shadeExit && block == ShadeBlock.NOTIFICATIONS_BLOCKED) {
                ActionRow("Allow Bastion's notifications", onClick = { actions.allowNotifications() })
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

private const val SHADE_EXIT_FOOTER =
    "Swipe down and tap Exit kiosk to open the PIN. Other apps' notifications also show in the shade. " +
        "They can't open apps outside the kiosk."

@DarkPreviews @Composable
private fun KioskPageDark() = PreviewTheme(true) { KioskPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun KioskPageLight() = PreviewTheme(false) { KioskPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@DarkPreviews @Composable
private fun KioskPageShadeDark() = PreviewTheme(true) { KioskPage(PreviewAdmin.shadeOn, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun KioskPageShadeLight() = PreviewTheme(false) { KioskPage(PreviewAdmin.shadeOn, PreviewAdmin.actions) {} }

@DarkPreviews @Composable
private fun KioskPageShadeBlockedDark() = PreviewTheme(true) { KioskPage(PreviewAdmin.shadeBlocked, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun KioskPageShadeBlockedLight() = PreviewTheme(false) { KioskPage(PreviewAdmin.shadeBlocked, PreviewAdmin.actions) {} }
