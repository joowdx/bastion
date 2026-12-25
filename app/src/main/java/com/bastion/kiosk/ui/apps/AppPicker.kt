package com.bastion.kiosk.ui.apps

import com.bastion.kiosk.ui.components.BusyIndicator
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.components.BottomDialog
import com.bastion.kiosk.ui.components.DialogButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val RowIcon = 40.dp

/** Picks one app (single-app mode) or several (multi-app mode), in a bottom dialog (FR-016). */
@Composable
fun AppPickerDialog(
    multiSelect: Boolean,
    selected: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val apps by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) { pickerRows(loadLaunchableApps(context), selected, context.packageName) }
    }
    val iconPx = with(LocalDensity.current) { RowIcon.roundToPx() }
    val icons = remember { mutableStateMapOf<String, ImageBitmap>() }
    var picked by rememberSaveable { mutableStateOf(selected) }

    BottomDialog(
        onDismiss = onDismiss,
        title = if (multiSelect) "Allowed apps" else "Pinned app",
        scrollable = false,
        buttons = {
            DialogButton("Cancel", onDismiss)
            DialogButton("Save", { onConfirm(picked) }, enabled = picked.isNotEmpty())
        },
    ) {
        val list = apps
        if (list == null) {
            BusyIndicator("Loading apps…")
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(list, key = { it.packageName }) { app ->
                    if (app.info != null && app.packageName !in icons) {
                        LaunchedEffect(app.packageName) {
                            icons[app.packageName] = withContext(Dispatchers.IO) { loadIcon(context, app.info, iconPx) }
                        }
                    }
                    val on = app.packageName in picked
                    val toggle = {
                        picked = when {
                            !multiSelect -> listOf(app.packageName)
                            on -> picked - app.packageName
                            else -> picked + app.packageName
                        }
                    }
                    val select = if (multiSelect) {
                        Modifier.toggleable(on, role = Role.Checkbox, onValueChange = { toggle() })
                    } else {
                        Modifier.selectable(on, role = Role.RadioButton, onClick = toggle)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(select).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (multiSelect) Checkbox(checked = on, onCheckedChange = null)
                        else RadioButton(selected = on, onClick = null)
                        Box(Modifier.size(RowIcon)) {
                            icons[app.packageName]?.let { Image(it, contentDescription = null, Modifier.size(RowIcon)) }
                        }
                        Column {
                            Text(
                                app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!app.installed) {
                                Text(
                                    "Not installed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
