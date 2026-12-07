package com.bastion.kiosk.ui.admin

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.appcontrol.RunPhase
import com.bastion.kiosk.ui.components.ActionRow
import com.bastion.kiosk.ui.components.Group
import com.bastion.kiosk.ui.components.GroupContent
import com.bastion.kiosk.ui.components.InfoRow
import com.bastion.kiosk.ui.components.WarningRow
import java.util.Date

/** True when the app control card belongs on the admin home (006 contracts/admin-ui.md). */
fun AdminUi.showAppControl(): Boolean =
    config.hardening.quietOtherApps || config.hardening.noAnimations ||
        appControl.status.owed > 0 || appControl.phase != RunPhase.Idle

/**
 * The app control status under the kiosk card (006 contracts/admin-ui.md "App control status").
 * [active] is the kiosk state the home shows.
 */
@Composable
fun AppControlStatus(ui: AdminUi, actions: AdminActions, active: Boolean) {
    val context = LocalContext.current
    val text = remember {
        val format = DateFormat.getTimeFormat(context)
        AppControlText(time = { format.format(Date(it)) })
    }
    val app = ui.appControl
    val status = app.status
    val phaseLine = text.phase(app.phase)
    Group(header = "App control") {
        val running = app.phase is RunPhase.Running
        val line = phaseLine ?: text.lastRun(status)
        if (line != null) {
            GroupContent {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                ) {
                    if (running) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(line, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (!running) {
            val failure = status.failure
            when {
                failure != null -> WarningRow(text.failure(failure))
                !active && status.owed > 0 -> WarningRow(text.owed(status.owed))
            }
            if (app.failedLabels.isNotEmpty()) InfoRow(text.failedApps(app.failedLabels), null)
            val setupNeeded = failure?.let(AppControlText::needsSetup) == true ||
                (app.setup.supported && !app.setup.ready && ui.config.hardening.quietOtherApps)
            if (setupNeeded) ActionRow("Set up app control", actions::openAppControlSetup)
            if (line == null && failure == null && status.owed == 0 && !setupNeeded) {
                InfoRow(if (active) "On while kiosk runs." else "Applies when kiosk starts.", null)
            }
        }
    }
}
