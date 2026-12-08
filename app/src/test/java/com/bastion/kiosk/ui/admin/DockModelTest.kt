package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.appcontrol.RunKind
import com.bastion.kiosk.appcontrol.RunPhase
import com.bastion.kiosk.appcontrol.RunStep
import com.bastion.kiosk.policy.KioskSwitch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 011 data-model.md DockModel stage rules; spec US1, US2. */
class DockModelTest {
    private val text = AppControlText(samsung = false, time = { "10:42" })

    private fun of(
        active: Boolean = false,
        switching: KioskSwitch = KioskSwitch.IDLE,
        problems: Boolean = false,
        phase: RunPhase = RunPhase.Idle,
    ) = DockModel.of(DockModel.Input(active, switching, problems, phase, "Single app · Home Assistant", text))

    @Test fun offIdleIsFullWidthStart() {
        val m = of()
        assertFalse(m.backShown)
        assertEquals(DockMain.START, m.main)
        assertEquals("Start kiosk", m.label)
        assertTrue(m.mainEnabled)
        assertFalse(m.mainDisabledLook)
        assertEquals(DockFill.None, m.fill)
        assertEquals("Kiosk off · Single app · Home Assistant", m.state)
        assertNull(m.runLine)
    }

    @Test fun startProblemsDisableStart() {
        val m = of(problems = true)
        assertFalse(m.mainEnabled)
        assertTrue(m.mainDisabledLook)
    }

    @Test fun startingSweepsAndIgnoresTaps() {
        val m = of(switching = KioskSwitch.STARTING)
        assertEquals("Starting…", m.label)
        assertEquals(DockFill.Sweep, m.fill)
        assertFalse(m.mainEnabled)
        assertFalse("keeps its colour mid-switch", m.mainDisabledLook)
        assertEquals("Kiosk off · Single app · Home Assistant", m.state)
    }

    @Test fun runningShowsBackAndStop() {
        val m = of(active = true)
        assertTrue(m.backShown)
        assertTrue(m.backEnabled)
        assertEquals(DockMain.STOP, m.main)
        assertEquals("Stop kiosk", m.label)
        assertTrue(m.mainEnabled)
        assertEquals("Kiosk running · Single app · Home Assistant", m.state)
    }

    @Test fun stoppingHidesBackAndSweepsFullWidthStop() {
        // Stop has already written active = false (007).
        val m = of(active = false, switching = KioskSwitch.STOPPING)
        assertFalse(m.backShown)
        assertFalse(m.backEnabled)
        assertEquals(DockMain.STOP, m.main)
        assertEquals("Stopping…", m.label)
        assertEquals(DockFill.Sweep, m.fill)
        assertFalse(m.mainEnabled)
        assertEquals("Kiosk running · Single app · Home Assistant", m.state)
    }

    @Test fun restoreAfterStopFillsStartBySteps() {
        val m = of(phase = RunPhase.Running(RunKind.RESTORE, RunStep.CONNECTING))
        assertEquals(DockMain.START, m.main)
        assertEquals("Start kiosk", m.label)
        assertEquals(DockFill.Steps(2 / 4f), m.fill)
        assertEquals("Restoring apps · step 2 of 4", m.runLine)
        assertEquals(m.runLine, m.progressDescription)
    }

    @Test fun startStaysAvailableDuringARestore() {
        assertTrue(of(phase = RunPhase.Running(RunKind.RESTORE, RunStep.RELEASING)).mainEnabled)
    }

    @Test fun setupRunSweeps() {
        val m = of(phase = RunPhase.Running(RunKind.SETUP, RunStep.PAIRING))
        assertEquals(DockFill.Sweep, m.fill)
        assertEquals("Setting up app control", m.runLine)
    }

    @Test fun waitingShowsInTheLineWithNoFill() {
        val m = of(phase = RunPhase.Waiting(RunKind.RESTORE))
        assertEquals(DockFill.None, m.fill)
        assertEquals("Waiting for Wi-Fi to restore apps.", m.runLine)
        assertTrue(m.mainEnabled)
    }

    @Test fun aRunWhileKioskRunsLeavesTheButtonsAlone() {
        val m = of(active = true, phase = RunPhase.Running(RunKind.QUIET, RunStep.CLOSING))
        assertTrue(m.backShown)
        assertTrue(m.mainEnabled)
        assertEquals(DockFill.None, m.fill)
        assertEquals("Quieting apps · step 4 of 7", m.runLine)
    }

    @Test fun stopWithNoRestoreGoesStraightToStart() {
        assertEquals(of(), of(switching = KioskSwitch.IDLE, phase = RunPhase.Idle))
        assertEquals(DockFill.None, of().fill)
    }
}
