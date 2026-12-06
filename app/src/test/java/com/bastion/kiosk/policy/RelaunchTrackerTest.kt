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
}
