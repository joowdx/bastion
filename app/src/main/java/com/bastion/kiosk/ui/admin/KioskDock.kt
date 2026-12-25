package com.bastion.kiosk.ui.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.components.ProgressButton
import com.bastion.kiosk.ui.components.ProgressButtonPadding
import com.bastion.kiosk.ui.theme.Motion
import com.bastion.kiosk.ui.theme.motion
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val ButtonGap = 12.dp

/**
 * The admin home's kiosk dock (011 contracts/kiosk-dock.md): the progress line above "Back to
 * kiosk" and the main button. Both buttons stay in the layout and share the row by an animated
 * fraction (research R1), so every change morphs in place. At a font size where a label wouldn't
 * fit in half the row they stack instead, the main button on top ([dockStacked]).
 */
@Composable
fun KioskDock(
    model: DockModel,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
) {
    val sizeMs = motion(Motion.MEDIUM)
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .animateContentSize(tween(sizeMs))
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            DockLine(model.runLine, muted)
        }
        val anyLine = model.runLine != null
        val gap by animateDpAsState(if (anyLine) 12.dp else 0.dp, tween(sizeMs), label = "gap")
        DockButtons(model, onStart, onStop, onBack, Modifier.padding(top = gap))
    }
}

/** A line that fades and folds in or out, keeping its last text while it leaves. */
@Composable
private fun DockLine(text: String?, color: Color) {
    val visible = remember { MutableTransitionState(text != null) }
    visible.targetState = text != null
    val last = remember { arrayOf(text) }
    if (text != null) last[0] = text
    val ms = motion(Motion.MEDIUM)
    AnimatedVisibility(
        visibleState = visible,
        enter = fadeIn(tween(ms)) + expandVertically(tween(ms)),
        exit = fadeOut(tween(ms)) + shrinkVertically(tween(ms)),
    ) {
        Crossfade(last[0].orEmpty(), animationSpec = tween(motion(Motion.SHORT)), label = "line") {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = color,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun DockButtons(
    model: DockModel,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val share by animateFloatAsState(
        if (model.backShown) 0.5f else 0f,
        tween(motion(Motion.PAGE), easing = Motion.EMPHASIZED),
        label = "backShare",
    )
    val colors = MaterialTheme.colorScheme
    val stop = model.main == DockMain.STOP
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val labelWidths = remember(measurer, labelStyle) {
        DockModel.LABELS.map { measurer.measure(it, labelStyle, softWrap = false, maxLines = 1).size.width }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stacked = with(LocalDensity.current) {
            dockStacked(labelWidths, constraints.maxWidth, ButtonGap.roundToPx(), ProgressButtonPadding.roundToPx())
        }
        Layout(
            // Stacked, Back slides out from the bottom edge while the dock grows to hold it.
            modifier = Modifier.fillMaxWidth().then(if (stacked) Modifier.clipToBounds() else Modifier),
            content = {
                ProgressButton(
                    label = DockModel.BACK,
                    container = colors.primaryContainer,
                    content = colors.primary,
                    onClick = onBack,
                    enabled = model.backEnabled,
                    wrapLabel = stacked,
                    modifier = Modifier.alpha((share * 2f).coerceIn(0f, 1f)),
                )
                ProgressButton(
                    label = model.label,
                    container = if (stop) colors.error else colors.primary,
                    content = if (stop) colors.onError else colors.onPrimary,
                    onClick = if (stop) onStop else onStart,
                    enabled = model.mainEnabled,
                    disabledLook = model.mainDisabledLook,
                    progress = (model.fill as? DockFill.Steps)?.fraction,
                    sweeping = model.fill == DockFill.Sweep,
                    progressDescription = model.progressDescription,
                    wrapLabel = stacked,
                )
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            if (stacked) {
                val full = Constraints(width, width, 0, constraints.maxHeight)
                val back = measurables[0].measure(full)
                val main = measurables[1].measure(full)
                val gap = ButtonGap.roundToPx()
                val backSpace = ((gap + back.height) * share * 2f).roundToInt()
                layout(width, main.height + backSpace) {
                    main.placeRelative(0, 0)
                    if (backSpace > 0) back.placeRelative(0, main.height + gap)
                }
            } else {
                val gap = (ButtonGap.toPx() * share * 2f).roundToInt()
                val backWidth = ((width - gap) * share).roundToInt()
                val mainWidth = width - gap - backWidth
                val back = measurables[0].measure(Constraints(backWidth, backWidth, 0, constraints.maxHeight))
                val main = measurables[1].measure(Constraints(mainWidth, mainWidth, 0, constraints.maxHeight))
                val height = maxOf(main.height, if (backWidth > 0) back.height else 0)
                layout(width, height) {
                    if (backWidth > 0) back.placeRelative(0, 0)
                    main.placeRelative(backWidth + gap, 0)
                }
            }
        }
    }
}
