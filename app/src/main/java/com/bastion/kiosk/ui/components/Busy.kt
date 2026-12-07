package com.bastion.kiosk.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.R
import com.bastion.kiosk.ui.theme.LocalAnimationsOverride
import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled

/*
 * The only places Bastion draws progress (008 data-model.md ProgressForm,
 * contracts/progress-indicators.md). No other file may call a Material progress indicator
 * directly (NoRawProgressTest), so nothing can freeze when animations are off (FR-009).
 */

/**
 * The busy mark alone: a moving indicator when animations are on, a still hourglass when they're
 * off. Decorative; the caller provides the spoken label.
 */
@Composable
fun BusyMark(size: Dp = 20.dp, color: Color = MaterialTheme.colorScheme.primary) {
    if (rememberAnimationsEnabled()) {
        CircularProgressIndicator(
            color = color,
            strokeWidth = if (size >= 32.dp) 3.dp else 2.dp,
            modifier = Modifier.size(size),
        )
    } else {
        Icon(painterResource(R.drawable.ic_hourglass), contentDescription = null, tint = color, modifier = Modifier.size(size))
    }
}

/**
 * Work of unknown length (the Busy form): [BusyMark] with [label] beside it. The label is spoken
 * either way; with [showLabel] off it is only spoken.
 */
@Composable
fun BusyIndicator(
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    showLabel: Boolean = true,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.semantics(mergeDescendants = true) { if (!showLabel) contentDescription = label },
    ) {
        BusyMark(size)
        if (showLabel) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Work with known steps or a percentage (the Steps form): a still bar filled to [fraction]. It
 * never animates, so it looks the same whether animations are on or off (FR-007).
 */
@Composable
fun StepProgress(fraction: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = modifier.fillMaxWidth())
}

@Composable
private fun BusySamples() = Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    BusyIndicator("Checking…")
    BusyIndicator("Loading apps…", size = 32.dp)
    StepProgress(3 / 7f)
}

@LightPreview @Composable
private fun BusyAnimationsOn() = PreviewTheme(false) {
    CompositionLocalProvider(LocalAnimationsOverride provides true) { BusySamples() }
}

@DarkPreviews @Composable
private fun BusyAnimationsOff() = PreviewTheme(true) {
    CompositionLocalProvider(LocalAnimationsOverride provides false) { BusySamples() }
}
