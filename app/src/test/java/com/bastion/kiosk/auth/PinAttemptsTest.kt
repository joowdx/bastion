package com.bastion.kiosk.auth

import com.bastion.kiosk.auth.PinGate.Attempts
import com.bastion.kiosk.auth.PinGate.Result
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PIN attempts when the stored counter can't be written (001 FR-009). */
class PinAttemptsTest {
    private var stored = Attempts()
    private var broken = false
    private val attempts = PinAttempts(read = { stored }, write = { if (broken) throw IOException("disk full") else stored = it })

    @Test fun `counts in the store`() = runTest {
        assertEquals(Result.Wrong(4), attempts.attempt(correct = false, now = 0))
        assertEquals(1, stored.failed)
        assertEquals(Result.Ok, attempts.attempt(correct = true, now = 0))
        assertEquals(Attempts(), stored)
    }

    @Test fun `a failed write never refuses the correct PIN`() = runTest {
        stored = Attempts(failed = 3)
        broken = true
        assertEquals(Result.Ok, attempts.attempt(correct = true, now = 0))
    }

    @Test fun `a failed write gives no free tries`() = runTest {
        broken = true
        repeat(4) { i -> assertEquals(Result.Wrong(4 - i), attempts.attempt(correct = false, now = 0)) }
        assertEquals(Result.LockedOut(PinGate.BASE_LOCKOUT_MS), attempts.attempt(correct = false, now = 0))
        assertTrue(attempts.attempt(correct = true, now = 1) is Result.LockedOut)
        assertEquals(Result.Ok, attempts.attempt(correct = true, now = PinGate.BASE_LOCKOUT_MS))
    }

    @Test fun `tries counted in memory reach the store once it works again`() = runTest {
        broken = true
        repeat(2) { attempts.attempt(correct = false, now = 0) }
        broken = false
        assertEquals(Result.Wrong(2), attempts.attempt(correct = false, now = 0))
        assertEquals(3, stored.failed)
    }

    @Test fun `a higher stored count wins`() = runTest {
        broken = true
        attempts.attempt(correct = false, now = 0)
        stored = Attempts(failed = 3)
        assertEquals(Result.Wrong(1), attempts.attempt(correct = false, now = 0))
    }

    @Test fun `a running lockout is known before any attempt, saved or not`() = runTest {
        stored = Attempts(failed = 5, lockoutUntil = 30_000)
        assertEquals(30_000L, attempts.lockedUntil(now = 10_000))
        assertEquals(null, attempts.lockedUntil(now = 30_000))

        stored = Attempts()
        broken = true
        repeat(5) { attempts.attempt(correct = false, now = 0) }
        assertEquals(PinGate.BASE_LOCKOUT_MS, attempts.lockedUntil(now = 1))
    }

    @Test fun `a lockout in memory ends when recovery clears the PIN`() = runTest {
        broken = true
        repeat(5) { attempts.attempt(correct = false, now = 0) }
        broken = false
        attempts.reset()
        assertEquals(null, attempts.lockedUntil(now = 1))
        assertEquals(Result.Ok, attempts.attempt(correct = true, now = 1))
    }
}
