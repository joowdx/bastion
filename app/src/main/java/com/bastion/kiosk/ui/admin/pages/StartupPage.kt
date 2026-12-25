package com.bastion.kiosk.ui.admin.pages

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.schedule.KioskHours
import com.bastion.kiosk.ui.admin.AdminActions
import com.bastion.kiosk.ui.admin.AdminCategories
import com.bastion.kiosk.ui.admin.AdminCategory
import com.bastion.kiosk.ui.admin.AdminUi
import com.bastion.kiosk.ui.admin.HoursText
import com.bastion.kiosk.ui.admin.withDay
import com.bastion.kiosk.ui.admin.withEnd
import com.bastion.kiosk.ui.admin.withStart
import com.bastion.kiosk.ui.components.BastionScaffold
import com.bastion.kiosk.ui.components.CenterDialog
import com.bastion.kiosk.ui.components.DialogButton
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.NavRow
import com.bastion.kiosk.ui.components.RadioRow
import com.bastion.kiosk.ui.components.SwitchRow
import com.bastion.kiosk.ui.components.WarningRow
import com.bastion.kiosk.ui.components.PreviewTheme
import com.bastion.kiosk.ui.components.LightPreview
import com.bastion.kiosk.ui.components.DarkPreviews
import com.bastion.kiosk.ui.admin.PreviewAdmin
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/** What happens after a reboot, and kiosk hours (contracts/admin-navigation.md row "Startup"; 009 FR-011–FR-013). */
@Composable
fun StartupPage(ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    val hours = ui.config.kioskHours
    BastionScaffold(title = AdminCategory.STARTUP.title, onBack = onBack) {
        Group(header = "After a reboot") {
            listOf(BootBehavior.ALWAYS_KIOSK, BootBehavior.RESTORE_PREVIOUS, BootBehavior.OFF).forEach { b ->
                RadioRow(
                    AdminCategories.bootLabel(b),
                    ui.config.bootBehavior == b,
                    onClick = { actions.change { it.copy(bootBehavior = b) } },
                    enabled = !hours.enabled,
                    disabledReason = "Kiosk hours decide this",
                )
            }
        }
        KioskHoursGroup(
            hours = hours,
            exactAlarms = ui.hours.exactAlarms,
            onChange = { edit -> actions.change { it.copy(kioskHours = edit(it.kioskHours)) } },
        )
    }
}

private enum class Edge { START, END }

/**
 * 009 contracts/admin-ui.md "Startup › Kiosk hours". Only a valid schedule is ever saved
 * (FR-013): a time that makes Starts equal Ends, or turning off the last day, is refused with a
 * message on that row. Edits to an enabled schedule apply right away; BastionApp reschedules.
 */
@Composable
private fun KioskHoursGroup(hours: KioskHours, exactAlarms: Boolean, onChange: ((KioskHours) -> KioskHours) -> Unit) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    var editing by rememberSaveable { mutableStateOf<Edge?>(null) }
    var sameTime by rememberSaveable { mutableStateOf<Edge?>(null) }
    var lastDay by rememberSaveable { mutableStateOf(false) }

    Group(header = "Kiosk hours", footer = if (hours.enabled) HOURS_ON_FOOTER else HOURS_OFF_FOOTER) {
        SwitchRow(
            "Kiosk hours", hours.enabled, { v -> onChange { it.copy(enabled = v) } },
            summary = HoursText.summary(hours, is24Hour),
        )
        if (hours.enabled && !exactAlarms) {
            WarningRow("Times may be up to 10 minutes late. Allow Alarms & reminders for Bastion in Settings.")
        }
        NavRow("Starts", onClick = { editing = Edge.START }, summary = HoursText.time(hours.start, is24Hour))
        if (sameTime == Edge.START) RowError(SAME_TIME)
        NavRow(
            "Ends", onClick = { editing = Edge.END },
            summary = HoursText.time(hours.end, is24Hour) + if (hours.end < hours.start) " (next day)" else "",
        )
        if (sameTime == Edge.END) RowError(SAME_TIME)
        DaysRow(hours.days) { day ->
            if (day in hours.days && hours.days.size == 1) {
                lastDay = true
            } else {
                lastDay = false
                val on = day !in hours.days
                onChange { it.withDay(day, on) }
            }
        }
        if (lastDay) RowError("Pick at least one day")
    }

    editing?.let { edge ->
        TimeDialog(
            title = if (edge == Edge.START) "Kiosk starts at" else "Kiosk ends at",
            minutes = if (edge == Edge.START) hours.start else hours.end,
            is24Hour = is24Hour,
            onDismiss = { editing = null },
            onPick = { m ->
                editing = null
                val other = if (edge == Edge.START) hours.end else hours.start
                if (m == other) {
                    sameTime = edge
                } else {
                    sameTime = null
                    onChange { if (edge == Edge.START) it.withStart(m) else it.withEnd(m) }
                }
            },
        )
    }
}

/** Seven toggle chips, in the locale's week order, each with its full day name for TalkBack. */
@Composable
private fun DaysRow(days: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    val first = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text("Days", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        FlowRow(
            Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (0L until 7L).map { first.plus(it) }.forEach { day ->
                val full = HoursText.dayFull(day)
                FilterChip(
                    selected = day in days,
                    onClick = { onToggle(day) },
                    label = { Text(HoursText.dayShort(day), Modifier.semantics { contentDescription = full }) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    // The chip's own minimum interactive size makes each target 48 dp.
                )
            }
        }
    }
}

/** A validation message under the row it belongs to, read out when it appears. */
@Composable
private fun RowError(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** The Material 3 time picker in Bastion's dialog, in the device's 12- or 24-hour format. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, minutes: Int, is24Hour: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = is24Hour)
    CenterDialog(
        onDismiss = onDismiss,
        title = title,
        buttons = {
            DialogButton("Cancel", onDismiss)
            DialogButton("OK", { onPick(state.hour * 60 + state.minute) })
        },
    ) {
        TimePicker(state, Modifier.align(Alignment.CenterHorizontally))
    }
}

private const val SAME_TIME = "Starts and Ends can't be the same"
private const val HOURS_ON_FOOTER = "Kiosk starts and stops by itself at these times. Manual Start or Stop holds " +
    "until the next scheduled change. While kiosk hours are on, they decide the state after a reboot."
private const val HOURS_OFF_FOOTER = "Turn on to start and stop kiosk by itself at these times."

@DarkPreviews @Composable
private fun StartupPageDark() = PreviewTheme(true) { StartupPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun StartupPageLight() = PreviewTheme(false) { StartupPage(PreviewAdmin.off, PreviewAdmin.actions) {} }

@DarkPreviews @Composable
private fun StartupPageHoursDark() = PreviewTheme(true) { StartupPage(PreviewAdmin.hoursOn, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun StartupPageHoursLight() = PreviewTheme(false) { StartupPage(PreviewAdmin.hoursOn, PreviewAdmin.actions) {} }

@LightPreview @Composable
private fun StartupPageInexactLight() = PreviewTheme(false) { StartupPage(PreviewAdmin.hoursInexact, PreviewAdmin.actions) {} }
