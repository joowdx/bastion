package com.bastion.kiosk.auth

/**
 * PIN rules and lockout (FR-005, FR-009; data-model.md AdminCredential.failedAttempts,
 * AdminCredential.lockoutUntilWall). Pure: state in, state out.
 */
object PinGate {
    const val MAX_ATTEMPTS = 5
    const val BASE_LOCKOUT_MS = 30_000L
    const val MAX_LOCKOUT_MS = 15 * 60_000L

    data class Attempts(val failed: Int = 0, val lockoutUntil: Long = 0L)

    sealed interface Result {
        data object Ok : Result
        data class Wrong(val remainingBeforeLockout: Int) : Result
        data class LockedOut(val untilMillis: Long) : Result
    }

    fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it in '0'..'9' }

    /**
     * The end of the running lockout. One further away than its round could have set means the clock
     * went back; it is ignored, or a wrong clock could refuse the right PIN for years (001 R6).
     */
    fun lockedUntil(attempts: Attempts, now: Long): Long? =
        attempts.lockoutUntil.takeIf { it > now && it - now <= lockoutFor(attempts.failed / MAX_ATTEMPTS) }

    /** Returns the result of one attempt and the attempts state to store. */
    fun attempt(attempts: Attempts, correct: Boolean, now: Long): Pair<Result, Attempts> {
        lockedUntil(attempts, now)?.let { return Result.LockedOut(it) to attempts }
        if (correct) return Result.Ok to Attempts()

        val failed = attempts.failed + 1
        if (failed % MAX_ATTEMPTS != 0) {
            return Result.Wrong(MAX_ATTEMPTS - failed % MAX_ATTEMPTS) to attempts.copy(failed = failed)
        }
        val round = failed / MAX_ATTEMPTS
        val until = now + lockoutFor(round)
        return Result.LockedOut(until) to Attempts(failed = failed, lockoutUntil = until)
    }

    /** 30 s for round 1, doubling each round, capped at 15 min. */
    fun lockoutFor(round: Int): Long {
        var ms = BASE_LOCKOUT_MS
        repeat((round - 1).coerceAtLeast(0)) {
            ms = (ms * 2).coerceAtMost(MAX_LOCKOUT_MS)
        }
        return ms
    }
}
