package com.bastion.kiosk.ui.components

import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.R
import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled

/** Height of the bar once collapsed (FR-004). */
val CollapsedBarHeight = 64.dp

/**
 * Expanded height for a window [screenHeight] tall: 30% of it, capped at 200 dp. Short windows
 * (under 480 dp, such as a phone in landscape) start and stay collapsed (research R2).
 */
fun expandedBarHeight(screenHeight: Dp): Dp =
    if (screenHeight < 480.dp) CollapsedBarHeight
    else (screenHeight * 0.3f).coerceIn(CollapsedBarHeight, 200.dp)

/** The scroll behaviour every [BastionScaffold] uses; snaps when animations are off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberBarScrollBehavior(): TopAppBarScrollBehavior {
    val animate = rememberAnimationsEnabled()
    return TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        state = rememberTopAppBarState(),
        snapAnimationSpec = if (animate) spring(stiffness = 1600f) else snap(),
        flingAnimationSpec = if (animate) exponentialDecay() else null,
    )
}

/**
 * The One UI extended title bar (FR-003, FR-004): a viewing area with a large centred title and an
 * optional status line, which collapses as the content scrolls into a 64 dp bar with the title
 * beside an optional back button. Holds at most three [actions].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtendedTopBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    status: String? = null,
    statusColor: Color = MaterialTheme.colorScheme.primary,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val density = LocalDensity.current
    val screenHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val expanded = expandedBarHeight(screenHeight)
    val canExpand = expanded > CollapsedBarHeight
    val limit = with(density) { (CollapsedBarHeight - expanded).toPx() }
    val state = scrollBehavior.state
    SideEffect { if (state.heightOffsetLimit != limit) state.heightOffsetLimit = limit }

    val fraction = if (canExpand) state.collapsedFraction else 1f
    val height = expanded + with(density) { state.heightOffset.coerceIn(limit, 0f).toDp() }
    val expandedAlpha = (1f - fraction * 1.6f).coerceIn(0f, 1f)
    val collapsedAlpha = if (canExpand) ((fraction - 0.55f) / 0.45f).coerceIn(0f, 1f) else 1f

    Column(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            if (canExpand) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((height - CollapsedBarHeight).coerceAtLeast(0.dp))
                        .graphicsLayer { alpha = expandedAlpha },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        leading?.invoke()
                        Text(
                            title,
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (status != null) {
                            Text(
                                status,
                                style = MaterialTheme.typography.bodyLarge,
                                color = statusColor,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(CollapsedBarHeight)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .graphicsLayer { alpha = collapsedAlpha }
                        .then(if (canExpand) Modifier.clearAndSetSemantics {} else Modifier.semantics { heading() }),
                )
                actions()
            }
        }
    }
}
