package com.bastion.kiosk.auth

import java.io.IOException

/**
 * Runs PIN attempts against the stored counter (FR-009). When the counter can't be written, the
 * correct PIN still works, and wrong tries keep counting in memory, so a full disk gives no free ones.
 * One instance serves the PIN screen and the PIN dialogs (`BastionApp.pinAttempts`).
 */
class PinAttempts(
    private val read: suspend () -> PinGate.Attempts,
    private val write: suspend (PinGate.Attempts) -> Unit,
) {
    /** Wrong tries the store doesn't have yet. */
    private var unsaved: PinGate.Attempts? = null

    suspend fun attempt(correct: Boolean, now: Long): PinGate.Result {
        val (result, next) = PinGate.attempt(current(), correct, now)
        unsaved = next.takeIf { result != PinGate.Result.Ok }
        try {
            write(next)
            unsaved = null
        } catch (_: IOException) {
            // Kept in [unsaved] above.
        }
        return result
    }

    /** The end of a lockout that is already running, or null. */
    suspend fun lockedUntil(now: Long): Long? = PinGate.lockedUntil(current(), now)

    /** The PIN was cleared without entering it, and the stored counter with it (001 research R8). */
    fun reset() { unsaved = null }

    private suspend fun current(): PinGate.Attempts = listOfNotNull(read(), unsaved).maxBy { it.failed }
}
