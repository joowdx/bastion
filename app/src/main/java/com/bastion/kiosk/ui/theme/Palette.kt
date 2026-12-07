package com.bastion.kiosk.ui.theme

import kotlin.math.pow

/**
 * Bastion's colours as ARGB longs (data-model.md DesignTokens.Palette). Pure Kotlin, so
 * PaletteContrastTest checks every pair on the JVM. Keep `bastion_window` in res/values/themes.xml and values-night/themes.xml
 * equal to [background].
 */
data class Palette(
    val background: Long,
    val container: Long,
    val containerHigh: Long,
    val onBackground: Long,
    val onBackgroundMuted: Long,
    val accent: Long,
    val onAccent: Long,
    /** The accent at low opacity over [container], pre-blended so it stays testable. */
    val accentContainer: Long,
    val error: Long,
    val onError: Long,
    val outline: Long,
    val disabled: Long,
)

object Palettes {
    /** Dark is the primary design (FR-018). Accent: Rampart green brightened (research R5). */
    val Dark = Palette(
        background = 0xFF0E1110,
        container = 0xFF1A1F1D,
        containerHigh = 0xFF252B28,
        onBackground = 0xFFF2F5F3,
        onBackgroundMuted = 0xFFA9B3AE,
        accent = 0xFF3DDC97,
        onAccent = 0xFF04140D,
        accentContainer = 0xFF203D31,
        error = 0xFFFF6B5E,
        onError = 0xFF1F0503,
        outline = 0xFF6E7873,
        disabled = 0xFF5C6661,
    )

    /** Same layout and hierarchy on a light background; accent deepened (FR-018, FR-020). */
    val Light = Palette(
        background = 0xFFF1F4F2,
        container = 0xFFFFFFFF,
        containerHigh = 0xFFE4E9E6,
        onBackground = 0xFF101412,
        onBackgroundMuted = 0xFF4F5954,
        accent = 0xFF1E7A55,
        onAccent = 0xFFFFFFFF,
        accentContainer = 0xFFE4EFEB,
        error = 0xFFC3352B,
        onError = 0xFFFFFFFF,
        outline = 0xFF7A847F,
        disabled = 0xFFA3ACA7,
    )

    /** The launcher icon's background (research R9); the rook on it is white. */
    const val ICON_GREEN = 0xFF1F8A5EL
}

data class ContrastPair(val name: String, val foreground: Long, val background: Long, val minimum: Double)

private const val TEXT = 4.5
private const val UI = 3.0

/** Every pair the design relies on (data-model.md DesignTokens "Contrast pairs"). */
fun Palette.contrastPairs(): List<ContrastPair> = listOf(
    ContrastPair("text on background", onBackground, background, TEXT),
    ContrastPair("text on container", onBackground, container, TEXT),
    ContrastPair("text on raised container", onBackground, containerHigh, TEXT),
    ContrastPair("muted text on background", onBackgroundMuted, background, TEXT),
    ContrastPair("muted text on container", onBackgroundMuted, container, TEXT),
    ContrastPair("accent summary on container", accent, container, TEXT),
    ContrastPair("accent text on background", accent, background, TEXT),
    ContrastPair("button text on accent", onAccent, accent, TEXT),
    ContrastPair("error text on container", error, container, TEXT),
    ContrastPair("error text on background", error, background, TEXT),
    ContrastPair("button text on error", onError, error, TEXT),
    ContrastPair("icon on accent container", accent, accentContainer, UI),
    ContrastPair("outline on container", outline, container, UI),
    ContrastPair("outline on background", outline, background, UI),
    ContrastPair("switch thumb on accent track", onAccent, accent, UI),
    ContrastPair("rook on icon green", 0xFFFFFFFF, Palettes.ICON_GREEN, UI),
)

/** WCAG 2.x contrast ratio between two opaque colours. */
fun contrastRatio(a: Long, b: Long): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun luminance(argb: Long): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
