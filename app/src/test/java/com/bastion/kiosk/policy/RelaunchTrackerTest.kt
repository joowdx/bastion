package com.bastion.kiosk.policy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelaunchTrackerTest {
    @Test fun `third failure in a minute gives up`() {
        val t = RelaunchTracker()
        assertTrue(t.onAppEnded(0))
        assertTrue(t.onAppEnded(10_000))
        assertFalse(t.onAppEnded(20_000))
    }

    @Test fun `old failures fall out of the window`() {
        val t = RelaunchTracker()
        t.onAppEnded(0)
        t.onAppEnded(10_000)
        assertTrue(t.onAppEnded(70_001))
    }

    @Test fun `reset clears history`() {
        val t = RelaunchTracker()
        t.onAppEnded(0); t.onAppEnded(1)
        t.reset()
        assertTrue(t.onAppEnded(2))
    }

    @Test fun `exits after the app ran a while are normal closes`() {
        val t = RelaunchTracker()
        // Back on the app's first screen 10 s after each launch, many times in a minute.
        repeat(10) { i -> assertTrue(t.onAppEnded(i * 11_000L + 10_000, i * 11_000L)) }
    }

    @Test fun `quick exits still count as failed launches`() {
        val t = RelaunchTracker()
        assertTrue(t.onAppEnded(4_000, 0))
        assertTrue(t.onAppEnded(20_000, 18_000)) // ran 2 s
        assertTrue(t.onAppEnded(40_000, 25_000)) // ran 15 s: not counted
        assertFalse(t.onAppEnded(44_000, 41_000))
    }

    @Test fun `with exit records only crashes count`() {
        val t = RelaunchTracker()
        // Back-swiped 1 s after each launch: no crash record, never gives up.
        repeat(10) { i -> assertTrue(t.onAppEnded(i * 2_000L + 1_000, i * 2_000L, crashed = false)) }
        // Crashes count even after a long run.
        assertTrue(t.onAppEnded(100_000, 0, crashed = true))
        assertTrue(t.onAppEnded(110_000, 101_000, crashed = true))
        assertFalse(t.onAppEnded(130_000, 111_000, crashed = true))
    }
}
