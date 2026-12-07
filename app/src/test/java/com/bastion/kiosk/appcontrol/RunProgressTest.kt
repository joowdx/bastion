package com.bastion.kiosk.appcontrol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 008 data-model.md RunProgress.position, RunProgress.total, RunProgress.fraction (research R3). */
class RunProgressTest {
    private val quiet = listOf(
        RunStep.TURNING_ON_DEBUGGING, RunStep.CONNECTING, RunStep.READING_APPS, RunStep.CLOSING,
        RunStep.RESTRICTING, RunStep.RELEASING, RunStep.TURNING_OFF_DEBUGGING,
    )
    private val restore = listOf(
        RunStep.TURNING_ON_DEBUGGING, RunStep.CONNECTING, RunStep.RELEASING, RunStep.TURNING_OFF_DEBUGGING,
    )

    @Test fun quietHasSevenSteps() {
        quiet.forEachIndexed { i, step ->
            val p = RunProgress.of(RunKind.QUIET, step)
            assertEquals(step.name, i + 1, p.position)
            assertEquals(7, p.total)
            assertEquals((i + 1) / 7f, p.fraction!!, 0.0001f)
        }
    }

    @Test fun restoreHasFourSteps() {
        restore.forEachIndexed { i, step ->
            val p = RunProgress.of(RunKind.RESTORE, step)
            assertEquals(step.name, i + 1, p.position)
            assertEquals(4, p.total)
            assertEquals((i + 1) / 4f, p.fraction!!, 0.0001f)
        }
    }

    @Test fun stepsOutsideTheListHaveNoPosition() {
        for (kind in listOf(RunKind.QUIET, RunKind.RESTORE)) {
            for (step in listOf(RunStep.PAIRING, RunStep.CHECKING_ACCESS)) {
                val p = RunProgress.of(kind, step)
                assertNull(p.position)
                assertNull(p.fraction)
            }
        }
        listOf(RunStep.CLOSING, RunStep.RESTRICTING, RunStep.READING_APPS).forEach {
            assertNull(it.name, RunProgress.of(RunKind.RESTORE, it).position)
        }
    }

    @Test fun positionsNeverGoBackwards() {
        for ((kind, steps) in listOf(RunKind.QUIET to quiet, RunKind.RESTORE to restore)) {
            val positions = steps.map { RunProgress.of(kind, it).position!! }
            assertTrue(kind.name, positions.zipWithNext().all { (a, b) -> b > a })
        }
    }
}
