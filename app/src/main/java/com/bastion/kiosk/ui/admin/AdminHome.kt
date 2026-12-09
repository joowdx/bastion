package com.bastion.kiosk.ui.admin

import android.text.format.DateFormat
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.OnDeviceExit
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.ui.apps.AppLabels
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.NavRow
import com.bastion.kiosk.ui.components.RookMark
import com.bastion.kiosk.ui.components.WarningRow
import com.bastion.kiosk.ui.setup.NotDeviceOwnerCard
import com.bastion.kiosk.ui.setup.SetupChecklist
import com.bastion.kiosk.update.AppVersion
import java.util.Date

/** Labels for [packages], ready on the first frame so a package name never shows first. */
@Composable
fun rememberAppLabels(packages: List<String>): (String) -> String {
    val context = LocalContext.current
    val labels = remember(packages) { packages.associateWith { AppLabels.get(context, it) } }
    return { labels[it] ?: AppLabels.get(context, it) }
}

/** The inputs every category summary is built from, with the update check's result. */
@Composable
fun rememberSummaryInput(ui: AdminUi): SummaryInput {
    val label = rememberAppLabels(ui.config.allowedPackages)
    val installed = AppVersion.installed()
    val offered = ui.update.latestVersion?.let(AppVersion::parse)?.takeIf { AppVersion.isNewer(it, installed) }
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    return SummaryInput(ui.config, installed?.toString(), offered?.toString(), ui.knox.status, is24Hour, label)
}

/**
 * The admin home (contracts/admin-navigation.md "Admin home"; 011 contracts/kiosk-dock.md): the
 * Bastion header, any problem rows and the setup checklist, the category list, and the kiosk dock
 * with the state and start/stop at the bottom. [highlighted] marks the page shown beside it in
 * two-pane mode.
 */
@Composable
fun AdminHome(
    ui: AdminUi,
    actions: AdminActions,
    highlighted: AdminCategory?,
    onOpen: (AdminCategory) -> Unit,
) {
    val input = rememberSummaryInput(ui)
    val problems = ui.liveProblems
    val appText = rememberAppControlText()
    val app = ui.appControl
    val dock = DockModel.of(
        DockModel.Input(
            active = ui.state.active,
            switching = ui.switching,
            hasProblems = problems.isNotEmpty(),
            phase = app.phase,
            summary = AdminCategories.summary(AdminCategory.KIOSK, input),
            text = appText,
        ),
    )
    val hours = rememberHoursLines(ui, input.is24Hour)

    BastionScaffold(
        title = "Bastion",
        // The state and mode under the title; every start/stop and app-control progress is in the dock.
        status = dock.state,
        statusColor = if (dock.main == DockMain.STOP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        leading = { RookMark(size = 44.dp, modifier = Modifier.padding(bottom = 8.dp)) },
        bottomBar = if (ui.deviceOwner) ({
            KioskDock(dock, hours, onStart = actions::start, onStop = actions::stop, onBack = actions::backToKiosk)
        }) else null,
    ) {
        if (!ui.deviceOwner) {
            NotDeviceOwnerCard(onSelfProvision = actions::openSelfProvision)
        } else {
            // Run progress and waiting live in the dock; only problems show here (011 FR-002).
            val shownActive = dock.main == DockMain.STOP
            val appControl = HomeAppControl.of(app.phase, app.status, shownActive, app.setup, ui.config.hardening, appText)
            val noApps = StartProblem.NO_APPS in problems
            if (noApps || appControl is HomeAppControl.Warning) {
                Group {
                    // The checklist below covers the PIN and the combo; this row names the missing apps.
                    if (noApps) WarningRow(StartProblem.NO_APPS.message(), onClick = { onOpen(AdminCategory.KIOSK) })
                    if (appControl is HomeAppControl.Warning) {
                        WarningRow(appControl.text, onClick = { onOpen(appControl.opens) })
                    }
                }
            }
            val comboNeeded = ui.config.mode == KioskMode.SINGLE_APP
            if (!ui.hasPin || (comboNeeded && ui.onDeviceExits.isEmpty())) {
                SetupChecklist(
                    hasPin = ui.hasPin,
                    comboNeeded = comboNeeded,
                    comboOn = ui.comboOn,
                    onOpenExit = { onOpen(AdminCategory.KIOSK) },
                    onOpenAccessibility = actions::openAccessibility,
                    shadeOn = OnDeviceExit.SHADE in ui.onDeviceExits,
                )
            }
        }

        Group(header = "Settings") {
            AdminCategories.visible(ui.knoxAvailable).forEach { c ->
                NavRow(
                    title = c.title,
                    icon = c.icon,
                    summary = AdminCategories.summary(c, input),
                    marker = AdminCategories.marker(c, input),
                    markerDescription = "Update available",
                    selected = c == highlighted,
                    onClick = { onOpen(c) },
                )
            }
        }
    }
}

/** Plain words for app control, with times in the device's format. */
@Composable
fun rememberAppControlText(): AppControlText {
    val context = LocalContext.current
    return remember(context) {
        val format = DateFormat.getTimeFormat(context)
        AppControlText(time = { format.format(Date(it)) })
    }
}

@DarkPreviews @Composable
private fun AdminHomeOffDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.off, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeOffLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.off, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeOnDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.on, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeOnLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.on, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeNotOwnerDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.notOwner, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeNotOwnerLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.notOwner, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeStartingDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.starting, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeStartingLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.starting, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeStoppingDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.stopping, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeStoppingLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.stopping, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeRestoringLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.restoring, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeQuietingDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.quieting, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeQuietDoneLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.quietDone, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeStillOwedLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.stillOwed, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeRunFailedDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.runFailed, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeHoursDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.hoursOn, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeHoursHeldLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.hoursHeld, PreviewAdmin.actions, null) {} }

@DarkPreviews @Composable
private fun AdminHomeHoursSkippedDark() = PreviewTheme(true) { AdminHome(PreviewAdmin.hoursSkipped, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeHoursSkippedLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.hoursSkipped, PreviewAdmin.actions, null) {} }

@LightPreview @Composable
private fun AdminHomeWaitingLight() = PreviewTheme(false) { AdminHome(PreviewAdmin.waiting, PreviewAdmin.actions, null) {} }
