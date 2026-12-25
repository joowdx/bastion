package com.bastion.kiosk.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.config.Appearance
import com.bastion.kiosk.config.untilReadable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps Android's per-app night mode in step with Bastion's appearance (research R6), so window
 * themes from values-night follow the choice too. Android 12+ only; older versions paint the
 * window background from [BastionTheme].
 */
object AppearanceSync {
    /**
     * Applies the saved choice now and after every change, whether it comes from the Display page
     * or a configuration import: both write the same config.
     */
    fun start(app: BastionApp) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        app.scope.launch {
            // The store's own flow, not BastionApp.appearance: that starts at SYSTEM before the
            // saved value loads, which would flip the night mode once at every start.
            app.store.config.untilReadable("Bastion.Appearance").map { it.appearance }.distinctUntilChanged().collect { apply(app, it) }
        }
    }

    fun apply(context: Context, appearance: Appearance) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val manager = context.getSystemService(UiModeManager::class.java) ?: return
        manager.setApplicationNightMode(nightMode(appearance))
    }

    fun nightMode(appearance: Appearance): Int = when (appearance) {
        Appearance.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        Appearance.LIGHT -> UiModeManager.MODE_NIGHT_NO
        Appearance.DARK -> UiModeManager.MODE_NIGHT_YES
    }
}
