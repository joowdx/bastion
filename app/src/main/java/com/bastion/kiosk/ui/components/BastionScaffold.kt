package com.bastion.kiosk.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.theme.Space

/**
 * Every Bastion screen with a title: the [ExtendedTopBar] viewing area, a scrolling interaction
 * area with a readable maximum width (FR-006), and an optional [bottomBar] that keeps the main
 * action in the lower half of a phone (FR-005).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BastionScaffold(
    title: String,
    modifier: Modifier = Modifier,
    status: String? = null,
    statusColor: Color = MaterialTheme.colorScheme.primary,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollBehavior = rememberBarScrollBehavior()
    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val margin = if (maxWidth >= 600.dp) Space.tabletMargin else Space.phoneMargin
        Column(Modifier.fillMaxSize()) {
            ExtendedTopBar(
                title = title,
                scrollBehavior = scrollBehavior,
                status = status,
                statusColor = statusColor,
                onBack = onBack,
                leading = leading,
                actions = actions,
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = margin),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = Space.maxContent).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Space.groupGap),
                    ) {
                        Spacer(Modifier.height(Space.xs))
                        content()
                        Spacer(Modifier.height(Space.xl))
                        if (bottomBar == null) {
                            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
                        }
                    }
                }
            }
            if (bottomBar != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = margin, vertical = Space.m),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = Space.maxContent).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Space.s),
                        content = bottomBar,
                    )
                }
            }
        }
    }
}
