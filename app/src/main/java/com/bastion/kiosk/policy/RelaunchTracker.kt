package com.bastion.kiosk.policy

/**
 * Gives up relaunching the pinned app after [maxFailures] failures within [windowMillis]
 * (FR-016a). When Android's exit records are readable ([AppExits]), only a crash is a failure and
 * any other close (the app finishing itself; Back on its first screen only if the locked start
 * was refused) is relaunched
 * without counting. Without them, an exit less than [minRunMillis] after launch counts.
 */
class RelaunchTracker(
    private val maxFailures: Int = 3,
    private val windowMillis: Long = 60_000L,
    private val minRunMillis: Long = 5_000L,
) {
    private val failures = ArrayDeque<Long>()

    /**
     * Records that the pinned app, started at [startedMillis], ended at [nowMillis] (same clock);
     * [crashed] is what [AppExits] said, null if unknown. Returns true if Bastion should relaunch.
     */
    fun onAppEnded(nowMillis: Long, startedMillis: Long = nowMillis, crashed: Boolean? = null): Boolean {
        when (crashed) {
            false -> return true
            true -> Unit
            null -> if (nowMillis - startedMillis >= minRunMillis) return true
        }
        failures.addLast(nowMillis)
        while (failures.isNotEmpty() && nowMillis - failures.first() > windowMillis) {
            failures.removeFirst()
        }
        return failures.size < maxFailures
    }

    fun reset() = failures.clear()
}
