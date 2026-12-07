package com.bastion.kiosk.policy

import com.bastion.kiosk.policy.StopStep.APPLY_OFF_PLAN
import com.bastion.kiosk.policy.StopStep.CUT_KIOSK_APPS
import com.bastion.kiosk.policy.StopStep.LEAVE_LOCK_TASK
import org.junit.Assert.assertEquals
import org.junit.Test

class StopSequenceTest {
    @Test fun lockedWithLeaveAction() {
        assertEquals(
            listOf(CUT_KIOSK_APPS, LEAVE_LOCK_TASK, APPLY_OFF_PLAN),
            StopSequence.steps(lockTaskActive = true, hasLeaveAction = true),
        )
    }

    @Test fun lockedWithoutLeaveAction() {
        assertEquals(
            listOf(CUT_KIOSK_APPS, APPLY_OFF_PLAN),
            StopSequence.steps(lockTaskActive = true, hasLeaveAction = false),
        )
    }

    @Test fun notLockedWithLeaveAction() {
        assertEquals(listOf(APPLY_OFF_PLAN), StopSequence.steps(lockTaskActive = false, hasLeaveAction = true))
    }

    @Test fun notLockedWithoutLeaveAction() {
        assertEquals(listOf(APPLY_OFF_PLAN), StopSequence.steps(lockTaskActive = false, hasLeaveAction = false))
    }

    @Test fun alwaysEndsWithOffPlan() {
        for (locked in listOf(true, false)) for (leave in listOf(true, false)) {
            assertEquals(APPLY_OFF_PLAN, StopSequence.steps(locked, leave).last())
        }
    }
}
