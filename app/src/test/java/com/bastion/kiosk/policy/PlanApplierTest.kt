package com.bastion.kiosk.policy

import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.config.KioskConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanApplierTest {
    private val self = "com.bastion.kiosk"
    private val planner = KioskPlanner(self)
    private val allOn = KioskConfig(
        allowedPackages = listOf("com.example.app"),
        hardening = Hardening(
            blockSafeBoot = true, blockFactoryReset = true, keepScreenOn = true, lockVolume = true,
            blockUsbTransfer = true, blockAppInstalls = true, disableCamera = true,
            blockWifiBluetoothChanges = true, grantAppPermissions = true,
            quietOtherApps = true, noAnimations = true,
        ),
    )

    @Test fun allowlistIsSetFirst() {
        val fake = FakeKioskPolicy()
        PlanApplier.apply(fake, planner.plan(allOn, active = true))
        assertEquals("packages", fake.calls.first())
    }

    @Test fun startThenStopLeavesOnlySafeBoot() {
        val fake = FakeKioskPolicy()
        PlanApplier.apply(fake, planner.plan(allOn, active = true))
        assertEquals(listOf(self, "com.example.app"), fake.allowlist)
        assertTrue(fake.camera)
        assertTrue(fake.home)
        assertEquals(setOf("com.example.app"), fake.grantedApps)

        PlanApplier.apply(fake, planner.plan(allOn, active = false))
        assertEquals(emptyList<String>(), fake.allowlist)
        assertEquals(setOf(Restriction.SAFE_BOOT), fake.restrictions)
        assertFalse(fake.camera)
        assertFalse(fake.statusBar)
        assertTrue(fake.grantedApps.isEmpty())
        assertFalse(fake.stayOn)
        assertFalse(fake.home)
    }

    @Test fun applyingTwiceIsIdempotent() {
        val a = FakeKioskPolicy()
        val b = FakeKioskPolicy()
        val plan = planner.plan(allOn, active = true)
        PlanApplier.apply(a, plan)
        PlanApplier.apply(b, plan)
        PlanApplier.apply(b, plan)
        assertEquals(a.restrictions, b.restrictions)
        assertEquals(a.allowlist, b.allowlist)
        assertEquals(a.features, b.features)
    }

    @Test fun offPlanReleasesHomeEvenForAlwaysKiosk() {
        val fake = FakeKioskPolicy()
        fake.home = true
        PlanApplier.apply(fake, planner.plan(allOn.copy(bootBehavior = BootBehavior.ALWAYS_KIOSK), active = false))
        assertFalse(fake.home)
    }

    @Test fun offPlanPointsHomeAtTheLauncherAndOnPlanTakesItBack() {
        val launcher = "com.example.launcher/com.example.Home"
        val fake = FakeKioskPolicy()
        PlanApplier.apply(fake, planner.plan(allOn, active = false, previousLauncher = launcher))
        assertFalse(fake.home)
        assertEquals(launcher, fake.launcherHome)
        PlanApplier.apply(fake, planner.plan(allOn, active = true, previousLauncher = launcher))
        assertTrue(fake.home)
        assertNull(fake.launcherHome)
    }

    // --- 009 T012 ---

    @Test fun selfNotificationGrantGoesThroughThePolicy() {
        val fake = FakeKioskPolicy()
        PlanApplier.apply(fake, KioskPlanner(self, sdkInt = 33).plan(allOn.copy(shadeExit = true), active = true))
        assertEquals(setOf(self to Permission.POST_NOTIFICATIONS), fake.grantedPermissions)
        assertTrue("grant" in fake.calls)
        assertTrue(fake.calls.indexOf("grant") < fake.calls.indexOf("home"))

        val off = FakeKioskPolicy()
        PlanApplier.apply(off, KioskPlanner(self, sdkInt = 33).plan(allOn, active = true))
        assertTrue(off.grantedPermissions.isEmpty())
    }
}
