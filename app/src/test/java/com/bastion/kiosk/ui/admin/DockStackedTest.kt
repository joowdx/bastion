package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.appcontrol.RunPhase
import com.bastion.kiosk.policy.KioskSwitch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the dock's two buttons stack (005 FR-036, 011 contracts/kiosk-dock.md "Layout"). */
class DockStackedTest {
    /** A 360dp phone's dock is 328 wide, so each half has room for a 110 label. */
    private fun stacked(vararg labels: Int, row: Int = 328) =
        dockStacked(labels.toList(), row, gap = 12, buttonPadding = 24)

    @Test fun sideBySideWhileEveryLabelFits() {
        assertFalse(stacked(92, 75, 70))
        assertFalse("exactly fits", stacked(110))
    }

    @Test fun oneLabelTooWideStacksThem() {
        assertTrue(stacked(111))
        assertTrue(stacked(70, 120, 75))
    }

    @Test fun widerDockFitsTheSameLabels() {
        assertFalse(stacked(120, row = 400))
    }

    @Test fun oddWidthCountsTheNarrowerHalf() {
        // 329 leaves 317 for two buttons: 159 and 158, so one of them has only 110 for its label.
        assertFalse(stacked(110, row = 329))
        assertTrue(stacked(111, row = 329))
    }

    @Test fun everyLabelTheDockShowsIsMeasured() {
        val text = AppControlText(samsung = false, time = { "10:42" })
        val shown = KioskSwitch.entries.flatMap { switching ->
            listOf(true, false).map { active ->
                DockModel.of(DockModel.Input(active, switching, false, RunPhase.Idle, "", text)).label
            }
        }
        assertEquals(DockModel.LABELS.toSet(), shown.toSet() + DockModel.BACK)
    }
}
