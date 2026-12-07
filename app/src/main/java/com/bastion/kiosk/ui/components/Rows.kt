package com.bastion.kiosk.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.R
import com.bastion.kiosk.ui.theme.BastionShapes

/** Alpha for a row that is shown but can't be used (FR-009). */
private const val DIMMED = 0.45f

/**
 * The shared row layout: leading slot, title, optional summary, optional reason line when
 * disabled, trailing slot. Always at least 48 dp tall (FR-035).
 */
@Composable
private fun RowShell(
    title: String,
    modifier: Modifier,
    summary: String? = null,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    disabledReason: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (leading != null) Box(Modifier.alpha(if (enabled) 1f else DIMMED)) { leading() }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                modifier = Modifier.alpha(if (enabled) 1f else DIMMED),
            )
            if (summary != null) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = summaryColor,
                    modifier = Modifier.padding(top = 2.dp).alpha(if (enabled) 1f else DIMMED),
                )
            }
            if (!enabled && disabledReason != null) {
                Text(
                    disabledReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) {
            Row(
                Modifier.alpha(if (enabled) 1f else DIMMED),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
    }
}

/** Title, explanation and a switch at the right edge; the whole row toggles it (FR-008). */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    summary: String? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    RowShell(
        title = title,
        summary = summary,
        enabled = enabled,
        disabledReason = disabledReason,
        modifier = Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    ) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            ),
        )
    }
}

/** One choice of a set; the radio sits at the left like One UI's choice lists. */
@Composable
fun RadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    summary: String? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    RowShell(
        title = title,
        summary = summary,
        enabled = enabled,
        disabledReason = disabledReason,
        modifier = Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        leading = {
            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary),
            )
        },
    )
}

/**
 * Opens a page or picker: icon in an accent-tinted rounded container, title, the current value as
 * an accent summary (FR-008), and an optional marker dot (FR-012).
 */
@Composable
fun NavRow(
    title: String,
    onClick: () -> Unit,
    @DrawableRes icon: Int? = null,
    summary: String? = null,
    marker: Boolean = false,
    markerDescription: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    val shape = BastionShapes.IconContainer
    RowShell(
        title = title,
        summary = summary,
        summaryColor = MaterialTheme.colorScheme.primary,
        enabled = enabled,
        disabledReason = disabledReason,
        modifier = Modifier
            .then(if (selected) Modifier.padding(horizontal = 8.dp).clip(BastionShapes.Container).background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (selected) stateDescription = "Selected" },
        leading = icon?.let {
            {
                Box(
                    Modifier.size(40.dp).clip(shape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(it), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                }
            }
        },
        trailing = if (marker) {
            {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .semantics { contentDescription = markerDescription ?: "New" },
                )
            }
        } else null,
    )
}

/** Runs an action. [destructive] shows it in the error colour (FR-010). */
@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    summary: String? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    disabledReason: String? = null,
    @DrawableRes icon: Int? = null,
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    RowShell(
        title = title,
        summary = summary,
        titleColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        enabled = enabled,
        disabledReason = disabledReason,
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        leading = icon?.let { { Icon(painterResource(it), contentDescription = null, tint = tint) } },
    )
}

/** A read-only line: title and value, such as "This version". */
@Composable
fun InfoRow(title: String, value: String?, valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    RowShell(
        title = title,
        summary = value,
        summaryColor = valueColor,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    )
}

/**
 * A checklist item: done or not-done icon, title, optional summary, and an optional tonal button
 * at the right (FR-029).
 */
@Composable
fun StatusRow(
    title: String,
    done: Boolean,
    summary: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    RowShell(
        title = title,
        summary = summary,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = onAction == null) { stateDescription = if (done) "Done" else "Not done" },
        leading = {
            Icon(
                painterResource(if (done) R.drawable.ic_check else R.drawable.ic_pending),
                contentDescription = null,
                tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailing = if (actionLabel != null && onAction != null) {
            { TonalButton(actionLabel, onAction) }
        } else null,
    )
}

/** A problem that blocks the main action; tapping it opens where it can be fixed (FR-011). */
@Composable
fun WarningRow(text: String, onClick: (() -> Unit)? = null, summary: String? = null) {
    RowShell(
        title = text,
        summary = summary,
        modifier = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
        leading = {
            Icon(painterResource(R.drawable.ic_warning), contentDescription = "Warning", tint = MaterialTheme.colorScheme.error)
        },
    )
}

/** Horizontal breathing room for content placed directly in a group, such as text or a field. */
@Composable
fun GroupContent(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) { content() }
}
