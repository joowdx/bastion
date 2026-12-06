package com.bastion.kiosk.policy

/** Gives up relaunching the pinned app after [maxFailures] within [windowMillis] (FR-016a). */
class RelaunchTracker(
    private val maxFailures: Int = 3,
    private val windowMillis: Long = 60_000L,
) {
    private val failures = ArrayDeque<Long>()

    /** Records that the pinned app ended; returns true if Bastion should relaunch it. */
    fun onAppEnded(nowMillis: Long): Boolean {
        failures.addLast(nowMillis)
        while (failures.isNotEmpty() && nowMillis - failures.first() > windowMillis) {
            failures.removeFirst()
        }
        return failures.size < maxFailures
    }

    fun reset() = failures.clear()
}
