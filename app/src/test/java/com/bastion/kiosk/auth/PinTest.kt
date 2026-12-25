package com.bastion.kiosk.auth

import com.bastion.kiosk.auth.PinGate.Attempts
import com.bastion.kiosk.auth.PinGate.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinTest {
    @Test fun `hash round trip`() {
        val h = PinHasher.hash("4821")
        assertTrue(PinHasher.verify("4821", h))
        assertFalse(PinHasher.verify("4822", h))
    }

    @Test fun `salts differ per hash`() {
        assertNotEquals(PinHasher.hash("4821").salt, PinHasher.hash("4821").salt)
    }

    @Test fun `pin must be 4 to 8 digits`() {
        assertFalse(PinGate.isValidPin("123"))
        assertTrue(PinGate.isValidPin("1234"))
        assertTrue(PinGate.isValidPin("12345678"))
        assertFalse(PinGate.isValidPin("123456789"))
        assertFalse(PinGate.isValidPin("12a4"))
    }

    @Test fun `five wrong attempts lock for 30 s`() {
        var a = Attempts()
        repeat(4) { i ->
            val (r, next) = PinGate.attempt(a, correct = false, now = 0)
            assertEquals(Result.Wrong(4 - i), r)
            a = next
        }
        val (r, next) = PinGate.attempt(a, correct = false, now = 1_000)
        assertEquals(Result.LockedOut(31_000), r)
        // Even the right PIN is refused while locked.
        assertEquals(Result.LockedOut(31_000), PinGate.attempt(next, correct = true, now = 2_000).first)
        assertEquals(Result.Ok, PinGate.attempt(next, correct = true, now = 31_000).first)
    }

    @Test fun `lockout doubles per round up to 15 min`() {
        assertEquals(30_000L, PinGate.lockoutFor(1))
        assertEquals(60_000L, PinGate.lockoutFor(2))
        assertEquals(120_000L, PinGate.lockoutFor(3))
        assertEquals(15 * 60_000L, PinGate.lockoutFor(10))
    }

    @Test fun `second round locks for 60 s`() {
        var a = Attempts(failed = 5, lockoutUntil = 30_000)
        var last: Result = Result.Ok
        repeat(5) { val (r, n) = PinGate.attempt(a, false, 40_000); last = r; a = n }
        assertEquals(Result.LockedOut(100_000), last)
    }

    @Test fun `a lockout this code can't have set is ignored`() {
        val year = 365 * 24 * 60 * 60_000L
        val odd = Attempts(failed = 5, lockoutUntil = year)
        assertEquals(Result.Ok, PinGate.attempt(odd, correct = true, now = 0).first)
        // Longer than round 1 could set, though under the 15 min maximum.
        assertNull(PinGate.lockedUntil(Attempts(failed = 5, lockoutUntil = 60_000), now = 0))
    }

    @Test fun `a clock set back months after a lockout ended doesn't lock again`() {
        val month = 30 * 24 * 60 * 60_000L
        val ended = Attempts(failed = 5, lockoutUntil = 6 * month)
        assertEquals(Result.Ok, PinGate.attempt(ended, correct = true, now = 2 * month).first)
    }

    @Test fun `an ignored lockout keeps the failed count, so the next round doubles`() {
        var a = Attempts(failed = 5, lockoutUntil = 365 * 24 * 60 * 60_000L)
        var last: Result = Result.Ok
        repeat(5) { val (r, n) = PinGate.attempt(a, false, 1_000); last = r; a = n }
        assertEquals(Result.LockedOut(61_000), last)
    }

    @Test fun `every real lockout holds for its whole length`() {
        for (round in 1..8) {
            val now = 5_000L
            val (r, a) = PinGate.attempt(Attempts(failed = round * 5 - 1), correct = false, now = now)
            assertEquals(Result.LockedOut(now + PinGate.lockoutFor(round)), r)
            assertEquals(r, PinGate.attempt(a, correct = true, now = now).first)
            assertEquals(r, PinGate.attempt(a, correct = true, now = now + PinGate.lockoutFor(round) - 1).first)
            assertEquals(Result.Ok, PinGate.attempt(a, correct = true, now = now + PinGate.lockoutFor(round)).first)
        }
    }

    @Test fun `success resets the counter`() {
        val (_, a) = PinGate.attempt(Attempts(failed = 3), correct = true, now = 0)
        assertEquals(Attempts(), a)
    }
}
