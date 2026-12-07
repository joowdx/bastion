package com.bastion.kiosk.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp

/** data-model.md DesignTokens.Shapes. */
object BastionShapes {
    val Container = RoundedCornerShape(24.dp)
    val Dialog = RoundedCornerShape(28.dp)
    val IconContainer = RoundedCornerShape(12.dp)
    val Pill = CircleShape
    val Key = CircleShape
}

val MaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = BastionShapes.Container,
    extraLarge = BastionShapes.Dialog,
)

/** data-model.md DesignTokens.Spacing. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val groupGap = 16.dp
    val phoneMargin = 16.dp
    val tabletMargin = 24.dp
    /** Readable maximum width for content on wide screens (FR-006). */
    val maxContent = 640.dp
}

/** data-model.md DesignTokens.Motion. Durations drop to 0 when animations are off (FR-037). */
object Motion {
    const val SHORT = 150
    const val MEDIUM = 250
}

/** Whether the system's remove-animations setting is off. */
@Composable
fun rememberAnimationsEnabled(): Boolean = remember { ValueAnimator.areAnimatorsEnabled() }

/** [ms] when animations are on, 0 when they're off. */
@Composable
fun motion(ms: Int): Int = if (rememberAnimationsEnabled()) ms else 0
