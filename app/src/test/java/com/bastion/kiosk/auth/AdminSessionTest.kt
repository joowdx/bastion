package com.bastion.kiosk.auth

import com.bastion.kiosk.auth.AdminSession.Companion.TTL_MS
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 001 FR-017: how long one PIN entry keeps the admin screen open. */
@OptIn(ExperimentalCoroutinesApi::class)
class AdminSessionTest {
    private var now = 1_000L
    private val session = AdminSession { now }

    @Test fun `locked until the PIN is entered`() {
        assertFalse(session.isUnlocked())
        assertEquals(0L, session.remainingMs())
        session.unlock()
        assertTrue(session.isUnlocked())
        assertEquals(TTL_MS, session.remainingMs())
    }

    @Test fun `runs out after five minutes`() {
        session.unlock()
        now += TTL_MS - 1
        assertTrue(session.isUnlocked())
        now += 1
        assertFalse(session.isUnlocked())
        assertEquals(0L, session.remainingMs())
    }

    @Test fun `lock ends it at once`() {
        session.unlock()
        session.lock()
        assertFalse(session.isUnlocked())
    }

    @Test fun `a touch extends a session that is still valid`() {
        session.unlock()
        now += TTL_MS - 1
        session.touch()
        now += TTL_MS - 1
        assertTrue(session.isUnlocked())
    }

    @Test fun `a touch never brings back an expired or locked session`() {
        session.touch()
        assertFalse(session.isUnlocked())
        session.unlock()
        now += TTL_MS
        session.touch()
        assertFalse(session.isUnlocked())
        session.unlock()
        session.lock()
        session.touch()
        assertFalse(session.isUnlocked())
    }

    @Test fun `the PIN is asked whenever one is set and the session isn't open`() {
        assertTrue(session.needsPin(hasPin = true))
        session.unlock()
        assertFalse(session.needsPin(hasPin = true))
        now += TTL_MS
        assertTrue(session.needsPin(hasPin = true))
        assertFalse(session.needsPin(hasPin = false))
    }

    @Test fun `leaving the screen ends its session`() {
        session.unlock()
        val shown = session.claim()
        now += TTL_MS - 1
        session.touch()
        session.leave(shown)
        assertFalse(session.isUnlocked())
        assertTrue(session.needsPin(hasPin = true))
    }

    @Test fun `a screen reported gone late leaves the next PIN entry alone`() {
        session.unlock()
        val old = session.claim()
        session.lock()
        session.unlock()
        session.leave(old)
        assertTrue(session.isUnlocked())
    }

    @Test fun `closing one admin screen leaves the session to the one below`() {
        session.unlock()
        val above = session.claim()
        val below = session.claim() // back in front before Android stops the one above
        session.leave(above)
        assertTrue(session.isUnlocked())
        session.leave(below)
        assertFalse(session.isUnlocked())
    }

    @Test fun `coming to the front never extends or opens a session`() {
        session.claim()
        assertFalse(session.isUnlocked())
        session.unlock()
        now += TTL_MS - 1
        session.claim()
        now += 1
        assertFalse(session.isUnlocked())
    }

    // --- watch: the open admin screen ---

    private fun TestScope.watched(guarded: MutableStateFlow<Boolean>, unlocked: Boolean = true): Pair<AdminSession, () -> Int> {
        val s = AdminSession { currentTime }
        if (unlocked) s.unlock()
        var fired = 0
        backgroundScope.launch { s.watch(guarded) { fired++ } }
        runCurrent()
        return s to { fired }
    }

    @Test fun `an open screen is told once when the session runs out`() = runTest {
        val (_, fired) = watched(MutableStateFlow(true))
        advanceTimeBy(TTL_MS - 1); runCurrent()
        assertEquals(0, fired())
        advanceTimeBy(1); runCurrent()
        assertEquals(1, fired())
        advanceTimeBy(TTL_MS * 3); runCurrent()
        assertEquals(1, fired())
    }

    @Test fun `touches push the end back`() = runTest {
        val (s, fired) = watched(MutableStateFlow(true))
        advanceTimeBy(TTL_MS - 1); runCurrent()
        s.touch()
        advanceTimeBy(TTL_MS - 1); runCurrent()
        assertEquals(0, fired())
        advanceTimeBy(1); runCurrent()
        assertEquals(1, fired())
    }

    @Test fun `nothing happens without a PIN or during a switch`() = runTest {
        val guarded = MutableStateFlow(true)
        val (_, fired) = watched(guarded)
        guarded.value = false
        advanceTimeBy(TTL_MS * 2); runCurrent()
        assertEquals(0, fired())
    }

    @Test fun `a session that ran out during a switch is told after it`() = runTest {
        val guarded = MutableStateFlow(true)
        val (_, fired) = watched(guarded)
        guarded.value = false
        advanceTimeBy(TTL_MS); runCurrent()
        assertEquals(0, fired())
        guarded.value = true
        runCurrent()
        assertEquals(1, fired())
    }

    @Test fun `a first PIN set on an open screen starts the five minutes`() = runTest {
        val hasPin = MutableStateFlow(false)
        val (s, fired) = watched(hasPin, unlocked = false)
        s.unlock()
        hasPin.value = true
        advanceTimeBy(TTL_MS - 1); runCurrent()
        assertEquals(0, fired())
        advanceTimeBy(1); runCurrent()
        assertEquals(1, fired())
    }

    @Test fun `a start from a locked screen isn't sent to the PIN before it closes`() = runTest {
        val guarded = MutableStateFlow(false)
        val (_, fired) = watched(guarded, unlocked = false)
        guarded.value = true
        advanceTimeBy(TTL_MS * 2); runCurrent()
        assertEquals(0, fired())
    }
}
