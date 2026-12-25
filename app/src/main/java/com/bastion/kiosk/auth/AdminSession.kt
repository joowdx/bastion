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

    /** Changes with every unlock and [claim], so a screen that goes away can tell it was replaced. */
    private var id = 0

    fun unlock() {
        id++
        unlockedAt = clock()
    }

    fun lock() { unlockedAt = null }
    fun isUnlocked(): Boolean = remainingMs() > 0

    /** Whether the admin screen must ask for the PIN first, with kiosk on or off. */
    fun needsPin(hasPin: Boolean): Boolean = hasPin && !isUnlocked()

    /** An admin screen came to the front: the session is now its own. Returns the id for [leave]. */
    fun claim(): Int = ++id

    /**
     * The screen that claimed [id] went away: the session ends. Android can report it late, so the
     * session stays when the PIN was entered again or another admin screen claimed it meanwhile.
     */
    fun leave(id: Int) { if (id == this.id) lock() }

    fun remainingMs(): Long = unlockedAt?.let { (it + TTL_MS - clock()).coerceAtLeast(0) } ?: 0

    /** The admin did something: a session that is still valid starts over. An expired one stays expired. */
    fun touch() { if (isUnlocked()) unlockedAt = clock() }

    /**
     * Watches the session for the admin screen in front: [onExpired] runs once it has run out while
     * [guarded]. A locked session is left alone: that is Start, about to close the screen.
     */
    suspend fun watch(guarded: Flow<Boolean>, onExpired: () -> Unit) =
        guarded.distinctUntilChanged().collectLatest { on ->
            if (!on || unlockedAt == null) return@collectLatest
            while (isUnlocked()) delay(remainingMs())
            onExpired()
        }

    companion object : AdminSession(SystemClock::elapsedRealtime) {
        const val TTL_MS = 5 * 60_000L
    }
}
