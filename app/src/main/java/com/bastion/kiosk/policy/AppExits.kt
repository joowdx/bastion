package com.bastion.kiosk.policy

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

/**
 * Tells a crash of the pinned app from a normal close (FR-016a). Android keeps the last process
 * exits of every app with a reason; a close with Back leaves no record because the process keeps
 * running. Reading another app's records needs `android.permission.DUMP`, granted over adb during
 * setup.
 */
class AppExits(context: Context) {
    private val am = context.getSystemService(ActivityManager::class.java)
    private val pm = context.packageManager

    /**
     * True if [pkg]'s own process crashed at or after [sinceMillis] (wall clock), false if it
     * didn't, null if Bastion can't tell (Android 10 or older, or DUMP not granted).
     */
    fun crashedSince(pkg: String, sinceMillis: Long): Boolean? {
        if (Build.VERSION.SDK_INT < 30) return null
        return try {
            val uid = pm.getApplicationInfo(pkg, 0).uid
            val exits = am.getHistoricalProcessExitReasons(pkg, 0, MAX_RECORDS)
                .map { Exit(it.timestamp, it.reason, it.realUid) }
            crashed(exits, uid, sinceMillis)
        } catch (_: Exception) {
            null // SecurityException without the DUMP grant, or the app was just uninstalled
        }
    }

    /** One process exit, as Android records it; [uid] is the process's real uid (isolated processes differ). */
    data class Exit(val timestampMillis: Long, val reason: Int, val uid: Int)

    companion object {
        private const val MAX_RECORDS = 5

        // Inlined int constants, safe on every API level.
        @SuppressLint("InlinedApi")
        private val FAILURES = setOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
        )

        /**
         * True if one of [exits] since [sinceMillis] is a failure of the app itself. Records of
         * other uids (for example WebView's isolated renderer processes) are ignored.
         */
        fun crashed(exits: List<Exit>, appUid: Int, sinceMillis: Long): Boolean =
            exits.any { it.uid == appUid && it.timestampMillis >= sinceMillis && it.reason in FAILURES }
    }
}
