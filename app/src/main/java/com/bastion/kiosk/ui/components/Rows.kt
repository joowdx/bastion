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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.R
import com.bastion.kiosk.ui.theme.BastionShapes

/** Alpha for a row that is shown but can't be used (FR-009). */
private const val DIMMED = 0.45f

private val RowGap = 16.dp

/** Below this a [StatusRow]'s text breaks inside words beside its button (005 FR-036). */
private val MinTextBesideButton = 160.dp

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
        modifier.rowFrame(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RowGap),
    ) {
        if (leading != null) Box(Modifier.alpha(if (enabled) 1f else DIMMED)) { leading() }
        RowText(title, summary, Modifier.weight(1f), summaryColor, titleColor, enabled, disabledReason)
        if (trailing != null) {
            Row(
                Modifier.alpha(if (enabled) 1f else DIMMED),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
    }
}

private fun Modifier.rowFrame() = fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 10.dp)

@Composable
private fun RowText(
    title: String,
    summary: String?,
    modifier: Modifier,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    Column(modifier) {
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
 * at the right, or under the text where that would squeeze it (FR-029, FR-036). [done] is null for
 * an item Bastion can't check yet: no icon, and no state read aloud.
 */
@Composable
fun StatusRow(
    title: String,
    done: Boolean?,
    summary: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val click = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    // One spoken item for the title and its state. The button stays an item of its own.
    val spoken = Modifier.semantics(mergeDescendants = true) {
        if (done != null) stateDescription = if (done) "Done" else "Not done"
    }
    val icon = @Composable {
        // The empty box keeps the title in line with the rows that have an icon.
        Box(Modifier.size(24.dp)) {
            if (done != null) {
                Icon(
                    painterResource(if (done) R.drawable.ic_check else R.drawable.ic_pending),
                    contentDescription = null,
                    tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (actionLabel == null || onAction == null) {
        RowShell(title = title, summary = summary, modifier = click.then(spoken), leading = icon)
        return
    }
    Layout(
        // A tappable row already reads its text as one item, so the state goes there.
        modifier = click.then(if (onClick != null) spoken else Modifier).rowFrame(),
        content = {
            icon()
            RowText(title, summary, if (onClick != null) Modifier else spoken)
            TonalButton(actionLabel, onAction)
        },
    ) { (iconSlot, textSlot, buttonSlot), constraints ->
        val width = constraints.maxWidth
        val gap = RowGap.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val iconBox = iconSlot.measure(loose)
        val textStart = iconBox.width + gap
        val below = statusActionBelow(
            rowWidth = width,
            buttonWidth = buttonSlot.maxIntrinsicWidth(Constraints.Infinity),
            textWidth = textSlot.maxIntrinsicWidth(Constraints.Infinity),
            iconWidth = iconBox.width,
            gap = gap,
            minText = MinTextBesideButton.roundToPx(),
        )
        val afterIcon = (width - textStart).coerceAtLeast(0)
        val button = buttonSlot.measure(loose.copy(maxWidth = afterIcon))
        val textWidth = if (below) afterIcon else afterIcon - gap - button.width
        val text = textSlot.measure(loose.copy(minWidth = textWidth, maxWidth = textWidth))

        val center = Alignment.CenterVertically
        if (below) {
            val line = maxOf(iconBox.height, text.height)
            val buttonTop = line + 8.dp.roundToPx()
            layout(width, buttonTop + button.height) {
                iconBox.placeRelative(0, center.align(iconBox.height, line))
                text.placeRelative(textStart, center.align(text.height, line))
                button.placeRelative(textStart, buttonTop)
            }
        } else {
            val height = maxOf(iconBox.height, text.height, button.height, constraints.minHeight)
            layout(width, height) {
                iconBox.placeRelative(0, center.align(iconBox.height, height))
                text.placeRelative(textStart, center.align(text.height, height))
                button.placeRelative(width - button.width, center.align(button.height, height))
            }
        }
    }
}

/**
 * Whether a [StatusRow]'s button goes under its text: beside the button the text would get less
 * than [minText], and less than the [textWidth] it needs to stay on one line. All in the same unit.
 */
fun statusActionBelow(
    rowWidth: Int,
    buttonWidth: Int,
    textWidth: Int,
    iconWidth: Int,
    gap: Int,
    minText: Int,
): Boolean = rowWidth - iconWidth - buttonWidth - 2 * gap < minOf(minText, textWidth)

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
