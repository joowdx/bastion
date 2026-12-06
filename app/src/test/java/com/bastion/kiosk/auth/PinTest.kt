package com.bastion.kiosk.auth

import com.bastion.kiosk.auth.PinGate.Attempts
import com.bastion.kiosk.auth.PinGate.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    @Test fun `success resets the counter`() {
        val (_, a) = PinGate.attempt(Attempts(failed = 3), correct = true, now = 0)
        assertEquals(Attempts(), a)
    }
}
