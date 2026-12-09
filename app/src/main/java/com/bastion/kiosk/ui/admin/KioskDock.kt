package com.bastion.kiosk.ui.admin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.components.ProgressButton
import com.bastion.kiosk.ui.theme.Motion
import com.bastion.kiosk.ui.theme.motion
import kotlin.math.roundToInt

private val ButtonGap = 12.dp

/**
 * The admin home's bottom bar (011): "Back to kiosk" and the main button. Both stay in the layout
 * and share the row by an animated fraction (research R1), so Stop grows to the full width and
 * shows its progress without anything jumping.
 */
@Composable
fun KioskDock(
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
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            ProgressButton(
                label = "Back to kiosk",
                container = colors.primaryContainer,
                content = colors.primary,
                onClick = onBack,
                enabled = model.backEnabled,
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
            )
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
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
