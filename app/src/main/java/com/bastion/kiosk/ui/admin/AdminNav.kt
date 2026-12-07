package com.bastion.kiosk.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    return androidx.compose.runtime.remember(state) { AdminNavState(state) }
}

/**
 * Hosts the admin home and the selected page (contracts/admin-navigation.md "Navigation rules").
 * Under [TwoPaneWidth] one pane shows at a time and Back returns to the home; at or above it the
 * home sits in a fixed pane beside the page, which shows the first category until one is chosen.
 *
 * Every page keeps its open dialog and typed text in `rememberSaveable`, and the page's place in
 * the tree doesn't change between one and two panes, so rotation and a pane switch keep both.
 */
@Composable
fun AdminNav(nav: AdminNavState, ui: AdminUi, actions: AdminActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= TwoPaneWidth
        val visible = AdminCategories.visible(ui.knoxAvailable)
        // A category that stopped being visible (Knox gone) falls back to the home.
        val selected = nav.selected?.takeIf { it in visible }
        val shown = selected ?: if (twoPane) visible.first() else null

        BackHandler(enabled = !twoPane && selected != null) { nav.reset() }

        Row(Modifier.fillMaxSize()) {
            if (twoPane || shown == null) {
                Box(if (twoPane) Modifier.width(HomePaneWidth).fillMaxHeight() else Modifier.weight(1f).fillMaxHeight()) {
                    AdminHome(
                        ui = ui,
                        actions = actions,
                        highlighted = if (twoPane) shown else null,
                        onOpen = { nav.selected = it },
                    )
                }
            }
            if (shown != null) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val onBack: (() -> Unit)? = if (twoPane) null else ({ nav.reset() })
                    key(shown) { Page(shown, ui, actions, onBack) }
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
