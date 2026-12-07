package com.bastion.kiosk.exit

import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import com.bastion.kiosk.policy.FakeKioskPolicy
import com.bastion.kiosk.policy.KioskPlanner
import com.bastion.kiosk.policy.KioskPolicy
import com.bastion.kiosk.policy.LockTaskFeature
import com.bastion.kiosk.policy.PlanApplier
import com.bastion.kiosk.policy.StopSequence
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 009 T010: the "Kiosk is on" notification follows every plan the controller applies (FR-002,
 * FR-010). KioskController wraps each plan in [ExitNotice.around]; these tests drive the same
 * pieces the controller does: start, every stop route through [StopSequence], and reapply.
 */
class ExitNotifierTest {
    private val self = "com.bastion.kiosk"
    private val planner = KioskPlanner(self, sdkInt = 33)
    private val single = KioskConfig(mode = KioskMode.SINGLE_APP, allowedPackages = listOf("com.shop.pos"))
    private val shade = single.copy(shadeExit = true)

    private class Device {
        val policy = FakeKioskPolicy()
        val notifier = FakeExitNotifier()
    }

    /** What KioskController.applyPlan does for one plan. */
    private suspend fun Device.applyPlan(config: KioskConfig, active: Boolean, policy: KioskPolicy = this.policy) =
        ExitNotice.around(notifier, config.shadeExit, active) {
            PlanApplier.apply(policy, planner.plan(config, active))
        }

    private suspend fun Device.start(config: KioskConfig) = applyPlan(config, active = true)

    private suspend fun Device.stop(
        config: KioskConfig,
        lockTaskActive: Boolean = true,
        leave: (suspend () -> Unit)? = {},
        cutPolicy: KioskPolicy = this.policy,
    ) = StopSequence.run(
        steps = StopSequence.steps(lockTaskActive, hasLeaveAction = leave != null),
        policy = cutPolicy,
        self = self,
        leave = leave,
        applyOffPlan = { applyPlan(config, active = false) },
        log = {},
    )

    @Test fun `only an active kiosk with the shade exit on wants the notification`() {
        assertTrue(ExitNotice.wanted(shadeExit = true, active = true))
        assertFalse(ExitNotice.wanted(shadeExit = false, active = true))
        assertFalse(ExitNotice.wanted(shadeExit = true, active = false))
        assertFalse(ExitNotice.wanted(shadeExit = false, active = false))
    }

    @Test fun `start posts the notification when the shade exit is on`() = runTest {
        val d = Device()
        d.start(shade)
        assertTrue(d.notifier.exitShown)
        assertEquals("showExit", d.notifier.calls.last())
    }

    @Test fun `the notification is posted only after the on plan opened the shade`() = runTest {
        val d = Device()
        var featuresWhenShown = -1
        val notifier = object : ExitNotifier by d.notifier {
            override fun showExit() { featuresWhenShown = d.policy.features; d.notifier.showExit() }
        }
        ExitNotice.around(notifier, shadeExit = true, active = true) {
            PlanApplier.apply(d.policy, planner.plan(shade, active = true))
        }
        assertEquals(LockTaskFeature.SYSTEM_INFO or LockTaskFeature.NOTIFICATIONS or LockTaskFeature.HOME, featuresWhenShown)
    }

    @Test fun `start never posts it when the shade exit is off`() = runTest {
        val d = Device()
        d.start(single)
        assertFalse(d.notifier.exitShown)
        assertFalse("showExit" in d.notifier.calls)
    }

    @Test fun `every stop route cancels it`() = runTest {
        for (lockTask in listOf(true, false)) for (withLeave in listOf(true, false)) {
            val d = Device()
            d.start(shade)
            d.stop(shade, lockTaskActive = lockTask, leave = if (withLeave) ({}) else null)
            assertFalse("lockTask=$lockTask leave=$withLeave", d.notifier.exitShown)
        }
    }

    @Test fun `a stop whose leave step fails still cancels it`() = runTest {
        val d = Device()
        d.start(shade)
        d.stop(shade, leave = { error("no session admin on screen") })
        assertFalse(d.notifier.exitShown)
    }

    @Test fun `a stop whose cut fails still cancels it`() = runTest {
        val d = Device()
        d.start(shade)
        val refusing = object : KioskPolicy by d.policy {
            override fun setLockTaskPackages(packages: List<String>) = error("refused")
        }
        d.stop(shade, cutPolicy = refusing)
        assertFalse(d.notifier.exitShown)
    }

    @Test fun `the notification is cancelled before the off plan, so a failing plan can't leave it`() = runTest {
        val d = Device()
        d.start(shade)
        val broken = object : KioskPolicy by d.policy {
            override fun setLockTaskFeatures(flags: Int) = error("refused")
        }
        runCatching { d.applyPlan(shade, active = false, policy = broken) }
        assertFalse(d.notifier.exitShown)
    }

    @Test fun `a stop after the setting was turned off still cancels it`() = runTest {
        val d = Device()
        d.start(shade)
        d.stop(single)
        assertFalse(d.notifier.exitShown)
    }

    @Test fun `turning the setting off during kiosk cancels it`() = runTest {
        val d = Device()
        d.start(shade)
        d.applyPlan(single, active = true) // reapply after the config change
        assertFalse(d.notifier.exitShown)
        assertEquals(LockTaskFeature.NONE, d.policy.features)
    }

    @Test fun `turning the setting on during kiosk posts it`() = runTest {
        val d = Device()
        d.start(single)
        d.applyPlan(shade, active = true)
        assertTrue(d.notifier.exitShown)
    }
}
