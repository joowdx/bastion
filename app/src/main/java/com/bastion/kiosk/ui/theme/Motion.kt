package com.bastion.kiosk.ui.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/** 008 data-model.md MotionPreference.animationsOn. */
object MotionPreference {
    /** Off only when the animator scale parses to 0; missing or unreadable counts as on. */
    fun from(scale: String?): Boolean = scale?.trim()?.toFloatOrNull()?.let { it != 0f } ?: true

    fun read(resolver: ContentResolver): Boolean =
        from(Settings.Global.getString(resolver, Settings.Global.ANIMATOR_DURATION_SCALE))
}

/** Forces a motion state for previews, instead of the device setting. */
val LocalAnimationsOverride = staticCompositionLocalOf<Boolean?> { null }

/**
 * Whether the system's remove-animations setting is off, kept current while on screen, so every
 * indicator switches form within a second of the setting changing (008 FR-009, research R1).
 */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val override = LocalAnimationsOverride.current
    val live = rememberLiveAnimations()
    return override ?: live
}

@Composable
private fun rememberLiveAnimations(): Boolean {
    if (LocalInspectionMode.current) return true
    val resolver = LocalContext.current.contentResolver
    var on by remember(resolver) { mutableStateOf(MotionPreference.read(resolver)) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                on = MotionPreference.read(resolver)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer,
        )
        on = MotionPreference.read(resolver)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return on
}
