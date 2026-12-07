package com.bastion.kiosk.ui.admin

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.appcontrol.RunProgress
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.exit.OnDeviceExit
import com.bastion.kiosk.policy.KioskSwitch
import com.bastion.kiosk.policy.StartProblem
import com.bastion.kiosk.ui.apps.AppLabels
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.BusyIndicator
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.DestructiveButton
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.GroupContent
import com.bastion.kiosk.ui.components.NavRow
import com.bastion.kiosk.ui.components.PrimaryButton
import com.bastion.kiosk.ui.components.RookMark
import com.bastion.kiosk.ui.components.StepProgress
import com.bastion.kiosk.ui.components.TonalButton
import com.bastion.kiosk.ui.components.WarningRow
import com.bastion.kiosk.ui.setup.NotDeviceOwnerCard
import com.bastion.kiosk.ui.setup.SetupChecklist
import com.bastion.kiosk.update.AppVersion
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.delay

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
 * The admin home (contracts/admin-navigation.md "Admin home"; FR-011, FR-012, FR-017): the kiosk
 * state readable at a glance, the main action in the bottom bar, the unfinished setup items and
 * the category list. [highlighted] marks the page shown beside it in two-pane mode.
 */
@Composable
fun AdminHome(
    ui: AdminUi,
    actions: AdminActions,
    highlighted: AdminCategory?,
    onOpen: (AdminCategory) -> Unit,
) {
    val input = rememberSummaryInput(ui)
    // Chosen from the switch first, so the bar and status don't flip partway through a switch
    // (007 contracts/admin-ui.md): stop writes active = false first, start writes true early.
    val active = when (ui.switching) {
        KioskSwitch.STOPPING -> true
        KioskSwitch.STARTING -> false
        KioskSwitch.IDLE -> ui.state.active
    }
    val problems = ui.liveProblems

    BastionScaffold(
        title = "Bastion",
        status = if (active) "Kiosk on" else "Kiosk off",
        statusColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        leading = { RookMark(size = 44.dp, modifier = Modifier.padding(bottom = 8.dp)) },
        bottomBar = when {
            active -> ({
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val stopping = ui.switching == KioskSwitch.STOPPING
                    TonalButton("Back to kiosk", actions::backToKiosk, Modifier.weight(1f), enabled = !stopping)
                    DestructiveButton(
                        "Stop kiosk", actions::stop, Modifier.weight(1f),
                        busy = stopping, busyLabel = "Stopping…",
                    )
                }
            })
            ui.deviceOwner -> ({
                PrimaryButton(
                    "Start kiosk", actions::start, Modifier.fillMaxWidth(),
                    enabled = problems.isEmpty(),
                    busy = ui.switching == KioskSwitch.STARTING, busyLabel = "Starting…",
                )
            })
            else -> null
        },
    ) {
        if (!ui.deviceOwner) {
            NotDeviceOwnerCard(onSelfProvision = actions::openSelfProvision)
        } else {
            val appText = rememberAppControlText()
            val app = ui.appControl
            val appControl = HomeAppControl.of(app.phase, app.status, active, app.setup, ui.config.hardening, appText)
            Group {
                GroupContent {
                    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                        Text(
                            if (active) "Kiosk is running" else "Kiosk is off",
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            AdminCategories.summary(AdminCategory.KIOSK, input),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        KioskHoursLines(ui, input.is24Hour)
                        when (appControl) {
                            is HomeAppControl.Running -> AppControlProgress(appText, appControl.progress)
                            is HomeAppControl.Waiting -> Text(
                                appText.waiting(appControl.kind),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                            else -> Unit
                        }
                    }
                }
                // The checklist below covers the PIN and the combo; the card names the missing apps.
                if (StartProblem.NO_APPS in problems) {
                    WarningRow(StartProblem.NO_APPS.message(), onClick = { onOpen(AdminCategory.KIOSK) })
                }
                if (appControl is HomeAppControl.Warning) {
                    WarningRow(appControl.text, onClick = { onOpen(appControl.opens) })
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

/**
 * 009 FR-019, FR-020: the next scheduled change or the hold, and a skipped scheduled start, while
 * kiosk hours are on. The clock is re-read every 30 s so "today" and "tomorrow" stay right.
 */
@Composable
private fun KioskHoursLines(ui: AdminUi, is24Hour: Boolean) {
    if (!ui.config.kioskHours.enabled) return
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val status = HoursText.status(
        ui.config.kioskHours, ui.hours.state, Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()), is24Hour,
    )
    status.next?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    status.skipped?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 4.dp),
        )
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

/**
 * A run in progress inside the status card: "Quieting apps · step n of 7", the step, and a still
 * bar (008 FR-002, FR-007). A step outside the fixed list has no position, so it shows busy.
 */
@Composable
private fun AppControlProgress(text: AppControlText, progress: RunProgress) {
    Column(Modifier.padding(top = 12.dp)) {
        val fraction = progress.fraction
        if (fraction != null) {
            Text(text.progressTitle(progress), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        } else {
            BusyIndicator(text.progressTitle(progress))
        }
        Text(
            AppControlText.stepLine(progress.step),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
        if (fraction != null) StepProgress(fraction, Modifier.padding(top = 8.dp))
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
