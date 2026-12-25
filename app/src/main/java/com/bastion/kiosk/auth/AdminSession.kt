package com.bastion.kiosk.auth

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * In-memory proof that the PIN was entered recently; gates the admin screen (FR-017). The app uses
 * the one in the companion. [clock] must be monotonic, so changing the device's time can't stretch it.
 */
open class AdminSession internal constructor(private val clock: () -> Long) {
    private var unlockedAt: Long? = null

    fun unlock() { unlockedAt = clock() }
    fun lock() { unlockedAt = null }
    fun isUnlocked(): Boolean = remainingMs() > 0

    fun remainingMs(): Long = unlockedAt?.let { (it + TTL_MS - clock()).coerceAtLeast(0) } ?: 0

    /** The admin did something: a session that is still valid starts over. An expired one stays expired. */
    fun touch() { if (isUnlocked()) unlock() }

    /**
     * Watches the session for the admin screen in front: [onExpired] runs once it has run out while
     * [guarded]. A screen that was never unlocked is left alone: that is Start, about to close it.
     */
    suspend fun watch(guarded: Flow<Boolean>, onExpired: () -> Unit) =
        guarded.distinctUntilChanged().collectLatest { on ->
            if (!on || !isUnlocked()) return@collectLatest
            while (isUnlocked()) delay(remainingMs())
            onExpired()
        }

    companion object : AdminSession(SystemClock::elapsedRealtime) {
        const val TTL_MS = 5 * 60_000L
    }
}
