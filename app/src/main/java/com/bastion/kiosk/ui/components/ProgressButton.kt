package com.bastion.kiosk.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.theme.BastionShapes
import com.bastion.kiosk.ui.theme.Motion
import com.bastion.kiosk.ui.theme.motion
import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.delay

/** How much of the button's width a sweep band covers. */
private const val BAND = 0.35f
private const val SWEEP_MS = 1200
private const val FILL_ALPHA = 0.18f

/** Space at each side of the label. */
val ProgressButtonPadding = 24.dp

/**
 * A pill button that changes in place (011 research R2, R3): its colours animate, its label
 * crossfades at a fixed size, and behind the label it can show a stepped fill ([progress], 0–1) or
 * a moving band ([sweeping]). While [enabled] is false it ignores taps but keeps its colours, so a
 * switch in progress never flashes grey; [disabledLook] draws Material's disabled colours.
 * With animations off every change is instant and a sweep becomes the still hourglass beside the
 * label (008 busy-button rule). The label is one unwrapped line, so it holds still while the
 * button's width animates; [wrapLabel] lets it wrap in a button whose width never changes.
 */
@Composable
fun ProgressButton(
    label: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    disabledLook: Boolean = false,
    progress: Float? = null,
    sweeping: Boolean = false,
    progressDescription: String? = null,
    wrapLabel: Boolean = false,
) {
    val animate = rememberAnimationsEnabled()
    val colorSpec = tween<Color>(motion(Motion.PAGE), easing = Motion.EMPHASIZED)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val bg by animateColorAsState(if (disabledLook) onSurface.copy(alpha = 0.12f) else container, colorSpec, label = "bg")
    val fg by animateColorAsState(if (disabledLook) onSurface.copy(alpha = 0.38f) else content, colorSpec, label = "fg")

    val fadeMs = motion(Motion.MEDIUM)
    val stepAlpha by animateFloatAsState(if (progress != null) 1f else 0f, tween(fadeMs), label = "stepAlpha")
    val sweepAlpha by animateFloatAsState(if (sweeping && animate) 1f else 0f, tween(fadeMs), label = "sweepAlpha")
    val fraction = rememberFillFraction(progress, fadeMs)
    val sweep = if (sweeping || sweepAlpha > 0f) rememberSweep(animate) else null
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(BastionShapes.Pill)
            .background(bg)
            .drawBehind {
                val band = fg.copy(alpha = FILL_ALPHA)
                if (stepAlpha > 0f) {
                    val w = size.width * fraction.value.coerceIn(0f, 1f)
                    val x = if (rtl) size.width - w else 0f
                    drawRect(band, Offset(x, 0f), Size(w, size.height), alpha = stepAlpha)
                }
                if (sweep != null && sweepAlpha > 0f) {
                    val w = size.width * BAND
                    val travel = -w + (size.width + w) * sweep.value
                    val x = if (rtl) size.width - travel - w else travel
                    drawRect(band, Offset(x, 0f), Size(w, size.height), alpha = sweepAlpha)
                }
            }
            .then(
                if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
                progressDescription?.let { stateDescription = it }
                if (progress != null) progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
            }
            .padding(horizontal = ProgressButtonPadding, vertical = 12.dp),
    ) {
        if (sweeping && !animate) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BusyMark(20.dp, fg)
                ButtonLabel(label, fg, wrapLabel)
            }
        } else {
            // Both labels fill the width and centre themselves, so neither moves as the other fades.
            Crossfade(label, Modifier.fillMaxWidth(), animationSpec = tween(motion(Motion.SHORT)), label = "label") {
                ButtonLabel(it, fg, wrapLabel, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ButtonLabel(text: String, color: Color, wrap: Boolean, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        maxLines = if (wrap) Int.MAX_VALUE else 1,
        softWrap = wrap,
        overflow = TextOverflow.Clip,
        modifier = modifier,
    )
}

/**
 * The stepped fill's width. It starts at its value with no replay (011 FR-015), grows to each new
 * step, and resets to empty only after the fill has faded out, so the next run grows from zero.
 */
@Composable
private fun rememberFillFraction(progress: Float?, fadeMs: Int): State<Float> {
    val fraction = remember { Animatable(progress ?: 0f) }
    val spec = tween<Float>(motion(Motion.PAGE), easing = Motion.EMPHASIZED)
    LaunchedEffect(progress) {
        if (progress == null) {
            delay(fadeMs.toLong())
            fraction.snapTo(0f)
        } else {
            fraction.animateTo(progress, spec)
        }
    }
    return fraction.asState()
}

/** 0 → 1 across the button, looping; held still when animations are off. */
@Composable
private fun rememberSweep(animate: Boolean): State<Float> {
    if (!animate) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "sweep").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
}
