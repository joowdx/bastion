package com.bastion.kiosk.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.ui.apps.AppPickerDialog
import com.bastion.kiosk.ui.apps.loadApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Mode, apps, display and boot settings (US1–US4). Every change is applied live (FR-015). */
@Composable
fun SettingsScreen(config: KioskConfig, onChange: ((KioskConfig) -> KioskConfig) -> Unit, knox: Boolean = false) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    val appLabels by produceState("", config.allowedPackages) {
        value = withContext(Dispatchers.IO) {
            loadApps(context, config.allowedPackages).joinToString { it.label }
        }
    }

    Column {
        SectionTitle("Mode")
        RadioRow(
            "Single app", config.mode == KioskMode.SINGLE_APP,
            onClick = { onChange { it.copy(mode = KioskMode.SINGLE_APP, allowedPackages = it.allowedPackages.take(1)) } },
            subtitle = "One app fills the screen and relaunches if it closes",
        )
        RadioRow(
            "Multiple apps", config.mode == KioskMode.MULTI_APP,
            onClick = { onChange { it.copy(mode = KioskMode.MULTI_APP) } },
            subtitle = "A home screen shows only the allowed apps",
        )
        Text(if (appLabels.isEmpty()) "No app chosen" else appLabels)
        OutlinedButton(onClick = { picking = true }) {
            Text(if (config.mode == KioskMode.SINGLE_APP) "Choose app" else "Choose apps")
        }

        SectionTitle("Display")
        SwitchRow(
            "Full screen", config.fullScreen, { v -> onChange { it.copy(fullScreen = v) } },
            subtitle = "Hides home and recents" + if (knox) "; with Knox also hides the bars for every app" else "",
        )
        SwitchRow(
            "Show status bar", config.statusBar, { v -> onChange { it.copy(statusBar = v) } },
            subtitle = "Clock and battery only, no notification shade",
            enabled = !config.fullScreen,
        )

        SectionTitle("After a reboot")
        RadioRow(
            "Always start kiosk", config.bootBehavior == BootBehavior.ALWAYS_KIOSK,
            onClick = { onChange { it.copy(bootBehavior = BootBehavior.ALWAYS_KIOSK) } },
        )
        RadioRow(
            "Restore previous state", config.bootBehavior == BootBehavior.RESTORE_PREVIOUS,
            onClick = { onChange { it.copy(bootBehavior = BootBehavior.RESTORE_PREVIOUS) } },
        )
        RadioRow(
            "Start normally", config.bootBehavior == BootBehavior.OFF,
            onClick = { onChange { it.copy(bootBehavior = BootBehavior.OFF) } },
        )

        HardeningSection(config.hardening) { h -> onChange { it.copy(hardening = h) } }
    }

    if (picking) {
        AppPickerDialog(
            multiSelect = config.mode == KioskMode.MULTI_APP,
            selected = config.allowedPackages,
            onDismiss = { picking = false },
            onConfirm = { apps ->
                picking = false
                onChange { it.copy(allowedPackages = apps) }
            },
        )
    }
}
