package com.bastion.kiosk.ui.theme

import androidx.core.graphics.drawable.toDrawable
import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bastion.kiosk.BastionApp
import com.bastion.kiosk.config.Appearance

/** The resolved palette, for the few places that need a colour Material has no role for. */
val LocalPalette = staticCompositionLocalOf { Palettes.Dark }

/** Whether the resolved appearance is dark. */
val LocalDark = staticCompositionLocalOf { true }

fun Long.color() = Color(this.toInt())

private fun Palette.scheme(dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = accent.color(), onPrimary = onAccent.color(),
        primaryContainer = accentContainer.color(), onPrimaryContainer = accent.color(),
        secondary = accent.color(), onSecondary = onAccent.color(),
        secondaryContainer = containerHigh.color(), onSecondaryContainer = onBackground.color(),
        tertiary = accent.color(), onTertiary = onAccent.color(),
        background = background.color(), onBackground = onBackground.color(),
        surface = background.color(), onSurface = onBackground.color(),
        surfaceVariant = containerHigh.color(), onSurfaceVariant = onBackgroundMuted.color(),
        surfaceContainerLowest = background.color(), surfaceContainerLow = container.color(),
        surfaceContainer = container.color(), surfaceContainerHigh = containerHigh.color(),
        surfaceContainerHighest = containerHigh.color(), surfaceBright = containerHigh.color(),
        surfaceDim = background.color(),
        error = error.color(), onError = onError.color(),
        outline = outline.color(), outlineVariant = containerHigh.color(),
    )
} else {
    lightColorScheme(
        primary = accent.color(), onPrimary = onAccent.color(),
        primaryContainer = accentContainer.color(), onPrimaryContainer = accent.color(),
        secondary = accent.color(), onSecondary = onAccent.color(),
        secondaryContainer = containerHigh.color(), onSecondaryContainer = onBackground.color(),
        tertiary = accent.color(), onTertiary = onAccent.color(),
        background = background.color(), onBackground = onBackground.color(),
        surface = background.color(), onSurface = onBackground.color(),
        surfaceVariant = containerHigh.color(), onSurfaceVariant = onBackgroundMuted.color(),
        surfaceContainerLowest = container.color(), surfaceContainerLow = container.color(),
        surfaceContainer = container.color(), surfaceContainerHigh = containerHigh.color(),
        surfaceContainerHighest = containerHigh.color(), surfaceBright = container.color(),
        surfaceDim = background.color(),
        error = error.color(), onError = onError.color(),
        outline = outline.color(), outlineVariant = containerHigh.color(),
    )
}

/**
 * Bastion's theme (research R5, R6). With no [appearance] it follows the saved setting live
 * (data-model.md KioskConfig.appearance), so a change reaches every open screen at once (SC-007a).
 * Previews pass [appearance] and never touch [BastionApp]. No dynamic colour (FR-020).
 */
@Composable
fun BastionTheme(appearance: Appearance? = null, content: @Composable () -> Unit) {
    val chosen = appearance ?: if (LocalInspectionMode.current) {
        Appearance.SYSTEM
    } else {
        val saved by BastionApp.from(LocalContext.current).appearance.collectAsStateWithLifecycle()
        saved
    }
    val dark = chosen.isDark(isSystemInDarkTheme())
    val palette = if (dark) Palettes.Dark else Palettes.Light

    if (!LocalInspectionMode.current) {
        val view = LocalView.current
        SideEffect {
            val activity = view.context.findActivity() ?: return@SideEffect
            // Android 12+ gets the right window colours from values-night via the app night mode
            // (AppearanceSync); older versions need the window painted by hand.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                activity.window.setBackgroundDrawable(palette.background.color().toArgb().toDrawable())
            }
            WindowInsetsControllerCompat(activity.window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(LocalPalette provides palette, LocalDark provides dark) {
        MaterialTheme(
            colorScheme = palette.scheme(dark),
            typography = BastionTypography,
            shapes = MaterialShapes,
            content = content,
        )
    }
}

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
