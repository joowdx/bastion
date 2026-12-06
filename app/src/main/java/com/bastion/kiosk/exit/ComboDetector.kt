package com.bastion.kiosk.exit

/**
 * Detects Volume Up + Volume Down held together for [holdMillis] (FR-008, research R5).
 * Feed it key events with a monotonic clock; [onKey] returns true exactly once per hold.
 * Pure: no Android classes.
 */
class ComboDetector(private val holdMillis: Long = 3_000L) {
    private var upDown = false
    private var downDown = false
    private var bothSince: Long? = null
    private var fired = false

    fun onKey(key: Key, pressed: Boolean, nowMillis: Long): Boolean {
        when (key) {
            Key.VOLUME_UP -> upDown = pressed
            Key.VOLUME_DOWN -> downDown = pressed
            Key.OTHER -> return false
        }
        if (upDown && downDown) {
            if (bothSince == null) bothSince = nowMillis
        } else {
            bothSince = null
            fired = false
        }
        return check(nowMillis)
    }

    /** Call periodically (or on key repeat) while keys are held. */
    fun check(nowMillis: Long): Boolean {
        val since = bothSince ?: return false
        if (!fired && nowMillis - since >= holdMillis) {
            fired = true
            return true
        }
        return false
    }

    val isHolding: Boolean get() = bothSince != null && !fired

    enum class Key { VOLUME_UP, VOLUME_DOWN, OTHER }
}
