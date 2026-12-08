package com.bastion.kiosk.ui.theme

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.bastion.kiosk.provision.SetupStep

/** 010 data-model.md PageMotion: how one screen change moves. */
enum class PageMotion { FORWARD, BACK, FADE, NONE }

/** 010 data-model.md PageMotions. Pure, so the rules are unit-tested; the first match wins. */
object PageMotions {
    /** [from]/[to] are admin pages; `null` is the admin home. */
    fun admin(from: Any?, to: Any?, twoPane: Boolean, animationsOn: Boolean): PageMotion = when {
        !animationsOn -> PageMotion.NONE
        from == to -> PageMotion.NONE
        twoPane -> PageMotion.FADE
        from == null -> PageMotion.FORWARD
        to == null -> PageMotion.BACK
        else -> PageMotion.FADE
    }

    fun setup(from: SetupStep, to: SetupStep, animationsOn: Boolean): PageMotion = when {
        !animationsOn -> PageMotion.NONE
        from == to -> PageMotion.NONE
        from == SetupStep.Failed || to == SetupStep.Failed -> PageMotion.FADE
        to.ordinal > from.ordinal -> PageMotion.FORWARD
        else -> PageMotion.FADE
    }
}

private const val FADE_OUT = 90

/**
 * The [ContentTransform] for [motion] (contracts/page-motion.md, research R3). FORWARD brings the
 * new page in from the trailing edge on top while the old one drifts a quarter width toward the
 * leading edge and fades; BACK is the mirror. Durations are scaled by the system animator setting.
 */
fun pageTransform(motion: PageMotion, layoutDirection: LayoutDirection): ContentTransform {
    // +1 is the trailing edge in LTR, the left edge in RTL.
    val trailing = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
    val slide = tween<IntOffset>(Motion.PAGE, easing = Motion.EMPHASIZED)
    val fade = tween<Float>(Motion.PAGE, easing = Motion.EMPHASIZED)
    return when (motion) {
        PageMotion.FORWARD -> ContentTransform(
            targetContentEnter = slideInHorizontally(slide) { trailing * it },
            initialContentExit = slideOutHorizontally(slide) { -trailing * it / 4 } + fadeOut(fade),
            targetContentZIndex = 1f,
            sizeTransform = SizeTransform(clip = false),
        )
        PageMotion.BACK -> ContentTransform(
            targetContentEnter = slideInHorizontally(slide) { -trailing * it / 4 } + fadeIn(fade),
            initialContentExit = slideOutHorizontally(slide) { trailing * it },
            targetContentZIndex = -1f,
            sizeTransform = SizeTransform(clip = false),
        )
        // Out first, then in, so the two pages never sit on top of each other half-faded.
        PageMotion.FADE -> ContentTransform(
            targetContentEnter = fadeIn(tween(Motion.PAGE - FADE_OUT, delayMillis = FADE_OUT, easing = LinearEasing)),
            initialContentExit = fadeOut(tween(FADE_OUT, easing = LinearEasing)),
            targetContentZIndex = 0f,
            sizeTransform = SizeTransform(clip = false),
        )
        PageMotion.NONE -> ContentTransform(
            EnterTransition.None, ExitTransition.None, 0f, SizeTransform(clip = false),
        )
    }
}

/**
 * Stops taps on content that is on its way out, so a double tap can't act on the page being left
 * (research R6). Touches pass through to the incoming content underneath or on top.
 */
@OptIn(ExperimentalAnimationApi::class)
fun Modifier.blockWhileLeaving(scope: AnimatedVisibilityScope): Modifier = pointerInput(scope) {
    awaitEachGesture {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (scope.transition.targetState == EnterExitState.PostExit) {
                event.changes.forEach { it.consume() }
            }
            if (event.changes.none { it.pressed }) break
        }
    }
}
