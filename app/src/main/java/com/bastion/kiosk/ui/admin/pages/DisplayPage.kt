package com.bastion.kiosk.ui.admin.pages

import androidx.compose.runtime.Composable
import com.bastion.kiosk.config.Appearance
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategories
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.RadioRow
import com.bastion.kiosk.ui.components.SwitchRow
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/** Bastion's own appearance and the kiosk's system bars (contracts/admin-navigation.md row "Display"). */
@Composable
fun DisplayPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    val config = ui.config
    BastionScaffold(title = AdminCategory.DISPLAY.title, onBack = onBack) {
        Group(header = "Bastion appearance", footer = "Applies to Bastion's own screens, not to the kiosk apps.") {
            Appearance.entries.forEach { a ->
                RadioRow(
                    AdminCategories.appearanceLabel(a),
                    selected = config.appearance == a,
                    onClick = { actions.change { it.copy(appearance = a) } },
                    summary = if (a == Appearance.SYSTEM) "Follows the device's dark theme setting" else null,
                )
            }
        }
        Group(header = "Kiosk display") {
            SwitchRow(
                "Full screen", config.fullScreen, { v -> actions.change { it.copy(fullScreen = v) } },
                summary = "Hides home and recents" + if (ui.knoxAvailable) "; with Knox also hides the bars for every app" else "",
            )
            SwitchRow(
                "Show status bar", config.statusBar, { v -> actions.change { it.copy(statusBar = v) } },
                // 009: with the shade exit on, the shade opens over the status bar.
                summary = if (config.shadeExit) "Clock and battery only" else "Clock and battery only, no notification shade",
                enabled = !config.fullScreen,
                disabledReason = "Only applies when Full screen is off",
            )
        }
    }
}

@DarkPreviews @Composable
private fun DisplayPageDark() = PreviewTheme(true) { DisplayPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun DisplayPageLight() = PreviewTheme(false) { DisplayPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
