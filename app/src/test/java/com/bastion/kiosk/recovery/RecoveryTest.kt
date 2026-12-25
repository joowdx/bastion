package com.bastion.kiosk.recovery

import com.bastion.kiosk.policy.KioskSwitch
import com.bastion.kiosk.policy.SwitchGate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryTest {
    private val gate = SwitchGate()
    private var stops = 0

    /** As KioskController.stop: false, with no effect, while another switch runs. */
    private suspend fun stop(takes: Long = 0): Boolean {
        if (!gate.tryBegin(KioskSwitch.STOPPING)) return false
        delay(takes)
        stops++
        gate.end()
        return true
    }

    @Test fun `stops at once when nothing runs`() = runTest {
        assertTrue(Recovery.stopWhenFree(gate.state) { stop() })
        assertEquals(1, stops)
        assertEquals(0, currentTime)
    }

    @Test fun `waits for a running start, then stops`() = runTest {
        gate.tryBegin(KioskSwitch.STARTING)
        launch { delay(800); gate.end() }
        assertTrue(Recovery.stopWhenFree(gate.state) { stop() })
        assertEquals(1, stops)
        assertEquals(800, currentTime)
    }

    @Test fun `gives up within the broadcast's time and says so`() = runTest {
        gate.tryBegin(KioskSwitch.STARTING)
        assertFalse(Recovery.stopWhenFree(gate.state) { stop() })
        assertEquals(0, stops)
        assertTrue("waited $currentTime ms", currentTime in 3_000..5_000)
    }

    @Test fun `a stop that has begun is never cut short`() = runTest {
        assertTrue(Recovery.stopWhenFree(gate.state) { stop(takes = 60_000) })
        assertEquals(1, stops)
    }

    @Test fun `the report says only what happened`() {
        assertEquals("kiosk stopped and PIN cleared via adb", Recovery.report(stopped = true, pinCleared = true))
        assertTrue("NOT stopped" in Recovery.report(stopped = false, pinCleared = true))
        assertTrue("PIN NOT cleared" in Recovery.report(stopped = true, pinCleared = false))
    }
}
