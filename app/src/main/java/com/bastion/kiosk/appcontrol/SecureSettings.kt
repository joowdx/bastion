package com.bastion.kiosk.appcontrol

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * The `Settings.Global` values Bastion writes itself with `WRITE_SECURE_SETTINGS`
 * (contracts/adb-commands.md "Settings Bastion writes itself"). No adb is involved.
 */
interface SecureSettings {
    /** True once setup has granted `WRITE_SECURE_SETTINGS`. */
    fun canWrite(): Boolean

    /** The current value, or null when unset. */
    fun get(name: String): String?

    /** Writes [value] (null clears it). False when the write was refused. */
    fun put(name: String, value: String?): Boolean

    companion object {
        const val ADB_WIFI_ENABLED = "adb_wifi_enabled"
        const val ADB_ALLOWED_CONNECTION_TIME = "adb_allowed_connection_time"
        const val WINDOW_ANIMATION_SCALE = "window_animation_scale"
        const val TRANSITION_ANIMATION_SCALE = "transition_animation_scale"
        const val ANIMATOR_DURATION_SCALE = "animator_duration_scale"

        val ANIMATION_SCALES = listOf(WINDOW_ANIMATION_SCALE, TRANSITION_ANIMATION_SCALE, ANIMATOR_DURATION_SCALE)
    }
}

/** [SecureSettings] over `Settings.Global`. */
class GlobalSecureSettings(context: Context) : SecureSettings {
    private val app = context.applicationContext

    override fun canWrite(): Boolean =
        app.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    override fun get(name: String): String? = Settings.Global.getString(app.contentResolver, name)

    override fun put(name: String, value: String?): Boolean = try {
        Settings.Global.putString(app.contentResolver, name, value)
    } catch (_: SecurityException) {
        false
    }
}
