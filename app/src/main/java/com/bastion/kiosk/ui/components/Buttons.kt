package com.bastion.kiosk.ui.components

import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.theme.BastionShapes

private val Padding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)

/**
 * The one filled accent action on a screen (FR-017). While [busy] it shows a progress indicator
 * in place of [text], is disabled, and reads [busyLabel] to screen readers (007 contracts/admin-ui.md).
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    busyLabel: String = text,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = BastionShapes.Pill,
        contentPadding = Padding,
        modifier = modifier.heightIn(min = 52.dp),
    ) { Label(text, busy, busyLabel) }
}

/** A secondary action: accent text on the accent container. */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    busyLabel: String = text,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = BastionShapes.Pill,
        contentPadding = Padding,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Label(text, busy, busyLabel) }
}

/** A low-emphasis text action in the accent colour, or the error colour when [destructive]. */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = BastionShapes.Pill,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Label(text) }
}

/** A filled destructive action in the error colour (FR-010, FR-022). */
@Composable
fun DestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    busyLabel: String = text,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = BastionShapes.Pill,
        contentPadding = Padding,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        modifier = modifier.heightIn(min = 52.dp),
    ) { Label(text, busy, busyLabel) }
}

@Composable
private fun Label(text: String, busy: Boolean = false, busyLabel: String = text) {
    if (busy) {
        // 008 contracts/progress-indicators.md "Busy button rules": the moving mark alone, or the
        // still hourglass beside the label when animations are off. Spoken as busyLabel either way.
        val animate = rememberAnimationsEnabled()
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) { if (animate) contentDescription = busyLabel },
        ) {
            BusyMark(20.dp, LocalContentColor.current)
            if (!animate) Text(busyLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    } else {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}
