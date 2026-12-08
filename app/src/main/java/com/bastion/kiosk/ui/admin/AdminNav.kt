package com.bastion.kiosk.ui.admin

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.theme.PageMotion
import com.bastion.kiosk.ui.theme.PageMotions
import com.bastion.kiosk.ui.theme.blockWhileLeaving
import com.bastion.kiosk.ui.theme.pageTransform
import com.bastion.kiosk.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.bastion.kiosk.ui.admin.pages.AboutPage
import com.bastion.kiosk.ui.admin.pages.DisplayPage
import com.bastion.kiosk.ui.admin.pages.HardeningPage
import com.bastion.kiosk.ui.admin.pages.KioskPage
import com.bastion.kiosk.ui.admin.pages.KnoxPage
import com.bastion.kiosk.ui.admin.pages.StartupPage
import com.bastion.kiosk.ui.admin.pages.TransferPage
import com.bastion.kiosk.ui.admin.pages.UpdatesPage

/** Windows at least this wide show the home and a page side by side (research R1). */
val TwoPaneWidth = 840.dp
private val HomePaneWidth = 400.dp

/**
 * Which admin page is open (data-model.md AdminNav.selected). `null` is the admin home. Saved
 * across rotation; [reset] when the admin area is left or unlocked again.
 */
@Stable
class AdminNavState(private val state: MutableState<AdminCategory?>) {
    var selected: AdminCategory?
        get() = state.value
        set(value) { state.value = value }

    fun reset() { selected = null }
}

@Composable
fun rememberAdminNav(): AdminNavState {
    val state = rememberSaveable { mutableStateOf<AdminCategory?>(null) }
    return remember(state) { AdminNavState(state) }
}

/**
 * Hosts the admin home and the selected page (contracts/admin-navigation.md "Navigation rules").
 * Under [TwoPaneWidth] one pane shows at a time and Back returns to the home; at or above it the
 * home sits in a fixed pane beside the page, which shows the first category until one is chosen.
 *
 * Changes move per 010 contracts/page-motion.md: in one pane a page slides in over the home and
 * back out again, and a back swipe previews the home while the finger moves; in two panes the
 * page area fades. A pane switch and a change with animations off are instant.
 *
 * Every page keeps its open dialog and typed text in `rememberSaveable`, and the page area is one
 * call site in both pane modes, so rotation and a pane switch keep both. The home keeps its own
 * state through [rememberSaveableStateHolder] while a page covers it.
 */
@Composable
fun AdminNav(nav: AdminNavState, ui: AdminUi, actions: AdminActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= TwoPaneWidth
        val visible = AdminCategories.visible(ui.knoxAvailable)
        // A category that stopped being visible (Knox gone) falls back to the home.
        val selected = nav.selected?.takeIf { it in visible }
        val shown = selected ?: if (twoPane) visible.first() else null
        val animationsOn = rememberAnimationsEnabled()
        val direction = LocalLayoutDirection.current

        val homeState = rememberSaveableStateHolder()
        val home: @Composable (AdminCategory?) -> Unit = { highlighted ->
            homeState.SaveableStateProvider("home") {
                AdminHome(ui = ui, actions = actions, highlighted = highlighted, onOpen = { nav.selected = it })
            }
        }

        val pages = remember { SeekableTransitionState(shown) }
        var lastTwoPane by remember { mutableStateOf(twoPane) }
        LaunchedEffect(shown, twoPane) {
            val paneChanged = twoPane != lastTwoPane
            lastTwoPane = twoPane
            if (pages.currentState == shown && pages.targetState == shown) return@LaunchedEffect
            val motion = PageMotions.admin(pages.currentState, shown, twoPane, animationsOn)
            if (paneChanged || motion == PageMotion.NONE) pages.snapTo(shown) else pages.animateTo(shown)
        }

        val scope = rememberCoroutineScope()
        PredictiveBackHandler(enabled = !twoPane && selected != null) { progress ->
            try {
                progress.collect { event ->
                    if (animationsOn) pages.seekTo(event.progress, targetState = null)
                }
                nav.reset()
            } catch (e: CancellationException) {
                // Swipe let go short of the edge: settle back on the page.
                scope.launch { pages.animateTo(pages.currentState) }
                throw e
            }
        }

        Box(Modifier.fillMaxSize()) {
            if (twoPane) {
                Box(Modifier.width(HomePaneWidth).fillMaxHeight()) { home(shown) }
            }
            rememberTransition(pages, label = "admin page").AnimatedContent(
                modifier = Modifier.fillMaxSize().padding(start = if (twoPane) HomePaneWidth else 0.dp),
                transitionSpec = {
                    pageTransform(PageMotions.admin(initialState, targetState, twoPane, animationsOn), direction)
                },
            ) { category ->
                val leaving = Modifier.fillMaxSize().blockWhileLeaving(this)
                if (category == null) {
                    // Never drawn in two panes: the fixed pane already shows the home.
                    if (!twoPane) Box(leaving) { home(null) }
                } else {
                    val onBack: (() -> Unit)? = if (twoPane) null else ({ nav.reset() })
                    Box(leaving.semantics { paneTitle = category.title }) { Page(category, ui, actions, onBack) }
                }
            }
        }
    }
}

@Composable
private fun Page(category: AdminCategory, ui: AdminUi, actions: AdminActions, onBack: (() -> Unit)?) {
    when (category) {
        AdminCategory.KIOSK -> KioskPage(ui, actions, onBack)
        AdminCategory.DISPLAY -> DisplayPage(ui, actions, onBack)
        AdminCategory.STARTUP -> StartupPage(ui, actions, onBack)
        AdminCategory.HARDENING -> HardeningPage(ui, actions, onBack)
        AdminCategory.TRANSFER -> TransferPage(ui, actions, onBack)
        AdminCategory.UPDATES -> UpdatesPage(ui, actions, onBack)
        AdminCategory.KNOX -> KnoxPage(ui, actions, onBack)
        AdminCategory.ABOUT -> AboutPage(ui, actions, onBack)
    }
}
