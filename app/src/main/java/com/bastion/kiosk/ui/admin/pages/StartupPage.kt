package com.bastion.kiosk.ui.admin.pages

import androidx.compose.runtime.Composable
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategories
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.RadioRow
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin

/** What happens after a reboot (contracts/admin-navigation.md row "Startup"). */
@Composable
fun StartupPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    BastionScaffold(title = AdminCategory.STARTUP.title, onBack = onBack) {
        Group(header = "After a reboot") {
            listOf(BootBehavior.ALWAYS_KIOSK, BootBehavior.RESTORE_PREVIOUS, BootBehavior.OFF).forEach { b ->
                RadioRow(
                    AdminCategories.bootLabel(b),
                    ui.config.bootBehavior == b,
                    onClick = { actions.change { it.copy(bootBehavior = b) } },
                )
            }
        }
    }
}

@DarkPreviews @Composable
private fun StartupPageDark() = PreviewTheme(true) { StartupPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun StartupPageLight() = PreviewTheme(false) { StartupPage(PreviewAdmin.off, PreviewAdmin.actions) {} }
