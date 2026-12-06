package com.bastion.kiosk.auth

import android.os.SystemClock

/** In-memory proof that the PIN was entered recently; gates the admin screen (FR-017). */
object AdminSession {
    private const val TTL_MS = 5 * 60_000L
    private var unlockedAt = Long.MIN_VALUE

    fun unlock() { unlockedAt = SystemClock.elapsedRealtime() }
    fun lock() { unlockedAt = Long.MIN_VALUE }
    fun isUnlocked(): Boolean =
        unlockedAt != Long.MIN_VALUE && SystemClock.elapsedRealtime() - unlockedAt < TTL_MS
}
