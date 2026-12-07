package com.bastion.kiosk.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchGateTest {
    @Test fun startsIdle() {
        assertEquals(KioskSwitch.IDLE, SwitchGate().state.value)
    }

    @Test fun beginStartingThenEnd() {
        val gate = SwitchGate()
        assertTrue(gate.tryBegin(KioskSwitch.STARTING))
        assertEquals(KioskSwitch.STARTING, gate.state.value)
        gate.end()
        assertEquals(KioskSwitch.IDLE, gate.state.value)
    }

    @Test fun beginStoppingThenEnd() {
        val gate = SwitchGate()
        assertTrue(gate.tryBegin(KioskSwitch.STOPPING))
        assertEquals(KioskSwitch.STOPPING, gate.state.value)
        gate.end()
        assertEquals(KioskSwitch.IDLE, gate.state.value)
    }

    @Test fun secondSwitchIsDroppedWhileOneRuns() {
        val gate = SwitchGate()
        assertTrue(gate.tryBegin(KioskSwitch.STARTING))
        assertFalse(gate.tryBegin(KioskSwitch.STOPPING))
        assertFalse(gate.tryBegin(KioskSwitch.STARTING))
        assertEquals(KioskSwitch.STARTING, gate.state.value)
    }

    @Test fun stopDropsStartAndStop() {
        val gate = SwitchGate()
        assertTrue(gate.tryBegin(KioskSwitch.STOPPING))
        assertFalse(gate.tryBegin(KioskSwitch.STARTING))
        assertFalse(gate.tryBegin(KioskSwitch.STOPPING))
        assertEquals(KioskSwitch.STOPPING, gate.state.value)
    }

    @Test fun endAfterAThrowReturnsToIdle() {
        val gate = SwitchGate()
        try {
            check(gate.tryBegin(KioskSwitch.STOPPING))
            try { error("policy call failed") } finally { gate.end() }
        } catch (_: IllegalStateException) {
        }
        assertEquals(KioskSwitch.IDLE, gate.state.value)
        assertTrue(gate.tryBegin(KioskSwitch.STARTING))
    }

    @Test(expected = IllegalArgumentException::class)
    fun idleIsNotASwitch() {
        SwitchGate().tryBegin(KioskSwitch.IDLE)
    }
}
