package com.bastion.kiosk.exit

/**
 * Knox reports long presses per key, not chords (research R9). Long-press reports for both
 * volume keys within [windowMs] count as the exit combo (FR-022).
 */
class LongPressPair(private val windowMs: Long = 1_000) {
    private var lastUp = Long.MIN_VALUE / 2
    private var lastDown = Long.MIN_VALUE / 2

    /** Returns true when this report completes the pair. */
    fun onLongPress(key: ComboDetector.Key, now: Long): Boolean {
        when (key) {
            ComboDetector.Key.VOLUME_UP -> lastUp = now
            ComboDetector.Key.VOLUME_DOWN -> lastDown = now
            ComboDetector.Key.OTHER -> return false
        }
        val paired = kotlin.math.abs(lastUp - lastDown) <= windowMs
        if (paired) {
            lastUp = Long.MIN_VALUE / 2
            lastDown = Long.MIN_VALUE / 2
        }
        return paired
    }
}
