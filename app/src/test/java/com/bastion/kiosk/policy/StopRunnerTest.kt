package com.bastion.kiosk.policy

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StopRunnerTest {
    private val self = "com.bastion.kiosk"
    private val allSteps = StopSequence.steps(lockTaskActive = true, hasLeaveAction = true)

    /** Records policy calls, the leave action and the off plan in one ordered list. */
    private class Recorder {
        val policy = FakeKioskPolicy().apply { allowlist = listOf("com.bastion.kiosk", "com.example.app") }
        val events = mutableListOf<String>()
        val logs = mutableListOf<String>()
        fun policyCalls() = policy.calls.map { "policy:$it" }
    }

    private suspend fun Recorder.run(
        steps: List<StopStep> = allSteps,
        policy: KioskPolicy = this.policy,
        leave: (suspend () -> Unit)? = { events += "leave" },
        offPlan: suspend () -> Unit = { events += "off-plan" },
    ) = StopSequence.run(steps, policy, self, leave, offPlan) { logs += it }

    @Test fun cutsToSelfFirst() = runTest {
        val r = Recorder()
        r.run(leave = { r.events += "leave:${r.policy.calls.size}" })
        assertEquals("packages", r.policy.calls.first())
        assertEquals(listOf(self), r.policy.allowlist)
        // The leave action ran after exactly one policy call (the cut).
        assertEquals(listOf("leave:1", "off-plan"), r.events)
    }

    @Test fun leaveRunsBeforeOffPlan() = runTest {
        val r = Recorder()
        r.run()
        assertEquals(listOf("leave", "off-plan"), r.events)
    }

    @Test fun failedCutSkipsLeaveButStillAppliesOffPlan() = runTest {
        val r = Recorder()
        val throwing = object : KioskPolicy by r.policy {
            override fun setLockTaskPackages(packages: List<String>) = error("refused")
        }
        r.run(policy = throwing)
        assertEquals(listOf("off-plan"), r.events)
    }

    @Test fun failedLeaveStillAppliesOffPlan() = runTest {
        val r = Recorder()
        r.run(leave = { error("no session admin on screen") })
        assertEquals(listOf("off-plan"), r.events)
    }

    @Test fun noLeaveActionSkipsLeave() = runTest {
        val r = Recorder()
        r.run(steps = StopSequence.steps(lockTaskActive = true, hasLeaveAction = false), leave = null)
        assertEquals(listOf("off-plan"), r.events)
        assertEquals(listOf("packages"), r.policy.calls)
    }

    @Test fun notLockedOnlyAppliesOffPlan() = runTest {
        val r = Recorder()
        r.run(steps = StopSequence.steps(lockTaskActive = false, hasLeaveAction = true))
        assertEquals(listOf("off-plan"), r.events)
        assertTrue(r.policy.calls.isEmpty())
    }

    @Test fun slowLeaveDelaysOffPlanRatherThanRacingIt() = runTest {
        val r = Recorder()
        r.run(leave = { delay(10_000); r.events += "leave" })
        assertEquals(listOf("leave", "off-plan"), r.events)
    }

    @Test fun logsEachStepWithContractNames() = runTest {
        val r = Recorder()
        r.run()
        assertEquals(listOf("cut-apps", "leave", "off-plan"), r.logs)
    }

    @Test fun logsFailures() = runTest {
        val r = Recorder()
        r.run(leave = { error("gone") })
        assertEquals("cut-apps", r.logs[0])
        assertTrue(r.logs[1].startsWith("leave failed"))
        assertEquals("off-plan", r.logs[2])
        assertFalse(r.logs.any { it.startsWith("off-plan failed") })
    }
}
