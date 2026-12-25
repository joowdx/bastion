package com.bastion.kiosk.policy

import android.app.admin.DevicePolicyManager
import android.os.UserManager
import com.bastion.kiosk.config.BootBehavior
import com.bastion.kiosk.config.Hardening
import com.bastion.kiosk.config.KioskConfig
import com.bastion.kiosk.config.KioskMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KioskPlannerTest {
    private val self = "com.bastion.kiosk"
    private val planner = KioskPlanner(self)
    private val single = KioskConfig(mode = KioskMode.SINGLE_APP, allowedPackages = listOf("com.shop.pos"))

    @Test fun `constants mirror the platform values`() {
        assertEquals(DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO, LockTaskFeature.SYSTEM_INFO)
        assertEquals(DevicePolicyManager.LOCK_TASK_FEATURE_HOME, LockTaskFeature.HOME)
        assertEquals(DevicePolicyManager.LOCK_TASK_FEATURE_OVERVIEW, LockTaskFeature.OVERVIEW)
        assertEquals(DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS, LockTaskFeature.GLOBAL_ACTIONS)
        assertEquals(UserManager.DISALLOW_SAFE_BOOT, Restriction.SAFE_BOOT)
        assertEquals(UserManager.DISALLOW_FACTORY_RESET, Restriction.FACTORY_RESET)
        assertEquals(UserManager.DISALLOW_ADJUST_VOLUME, Restriction.ADJUST_VOLUME)
        assertEquals(UserManager.DISALLOW_USB_FILE_TRANSFER, Restriction.USB_FILE_TRANSFER)
        assertEquals(UserManager.DISALLOW_INSTALL_APPS, Restriction.INSTALL_APPS)
        assertEquals(UserManager.DISALLOW_UNINSTALL_APPS, Restriction.UNINSTALL_APPS)
        assertEquals(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, Restriction.INSTALL_UNKNOWN_SOURCES)
        assertEquals(UserManager.DISALLOW_CONFIG_WIFI, Restriction.CONFIG_WIFI)
        assertEquals(UserManager.DISALLOW_CONFIG_BLUETOOTH, Restriction.CONFIG_BLUETOOTH)
    }

    @Test fun `single app plan allows only bastion and the pinned app`() {
        val plan = planner.plan(single, active = true)
        assertEquals(listOf(self, "com.shop.pos"), plan.lockTaskPackages)
        assertTrue(plan.statusBarDisabled)
        assertTrue(plan.bastionIsHome)
    }

    @Test fun `bastion and duplicates are never added twice`() {
        val cfg = single.copy(allowedPackages = listOf(self, "a", "a", " "))
        assertEquals(listOf(self, "a"), planner.plan(cfg, active = true).lockTaskPackages)
    }

    @Test fun `multi app plan keeps admin order`() {
        val cfg = KioskConfig(mode = KioskMode.MULTI_APP, allowedPackages = listOf("c", "a", "b"))
        assertEquals(listOf(self, "c", "a", "b"), planner.plan(cfg, active = true).lockTaskPackages)
    }

    @Test fun `home overview and power menu stay off without the shade exit`() {
        for (fs in listOf(true, false)) for (sb in listOf(true, false)) {
            val f = planner.plan(single.copy(fullScreen = fs, statusBar = sb), active = true).lockTaskFeatures
            assertEquals(0, f and (LockTaskFeature.HOME or LockTaskFeature.OVERVIEW or LockTaskFeature.GLOBAL_ACTIONS))
        }
    }

    @Test fun `status bar info only when full screen is off and status bar is on`() {
        fun info(fs: Boolean, sb: Boolean) =
            planner.plan(single.copy(fullScreen = fs, statusBar = sb), true).lockTaskFeatures and LockTaskFeature.SYSTEM_INFO != 0
        assertTrue(info(fs = false, sb = true))
        assertFalse(info(fs = false, sb = false))
        assertFalse(info(fs = true, sb = true))
        assertFalse(info(fs = true, sb = false))
    }

    @Test fun `every hardening toggle maps to its restriction`() {
        val all = Hardening(
            blockSafeBoot = true, blockFactoryReset = true, keepScreenOn = true, lockVolume = true,
            blockUsbTransfer = true, blockAppInstalls = true, disableCamera = true,
            blockWifiBluetoothChanges = true,
        )
        val plan = planner.plan(single.copy(hardening = all), active = true)
        assertEquals(KioskPlanner.ALL_MANAGED - Restriction.ADJUST_VOLUME, plan.restrictionsOn)
        assertEquals(setOf(Restriction.ADJUST_VOLUME), plan.restrictionsOff)
        assertTrue(plan.cameraDisabled)
        assertTrue(plan.stayOnWhilePluggedIn)
    }

    @Test fun `lock volume never sets the muting restriction`() {
        val plan = planner.plan(single.copy(hardening = Hardening(lockVolume = true)), active = true)
        assertFalse(Restriction.ADJUST_VOLUME in plan.restrictionsOn)
        assertTrue(Restriction.ADJUST_VOLUME in plan.restrictionsOff)
    }

    @Test fun `hardening off sets nothing and clears everything`() {
        val none = Hardening(
            blockSafeBoot = false, blockFactoryReset = false, keepScreenOn = false, lockVolume = false,
            blockUsbTransfer = false, blockAppInstalls = false, disableCamera = false,
            blockWifiBluetoothChanges = false,
        )
        val plan = planner.plan(single.copy(hardening = none), active = true)
        assertTrue(plan.restrictionsOn.isEmpty())
        assertEquals(KioskPlanner.ALL_MANAGED, plan.restrictionsOff)
        assertFalse(plan.cameraDisabled)
        assertFalse(plan.stayOnWhilePluggedIn)
    }

    @Test fun `stopping lifts every kiosk-only restriction but keeps safe boot blocked`() {
        val all = Hardening(lockVolume = true, blockUsbTransfer = true, blockAppInstalls = true,
            disableCamera = true, blockWifiBluetoothChanges = true)
        val plan = planner.plan(single.copy(hardening = all), active = false)
        assertEquals(setOf(Restriction.SAFE_BOOT), plan.restrictionsOn)
        assertEquals(KioskPlanner.ALL_MANAGED - Restriction.SAFE_BOOT, plan.restrictionsOff)
        assertTrue(plan.lockTaskPackages.isEmpty())
        assertFalse(plan.statusBarDisabled)
        assertFalse(plan.cameraDisabled)
        assertFalse(plan.stayOnWhilePluggedIn)
        assertEquals(KnoxPlan(), plan.knox)
    }

    @Test fun `on and off sets never overlap`() {
        for (active in listOf(true, false)) {
            val plan = planner.plan(single, active)
            assertTrue((plan.restrictionsOn intersect plan.restrictionsOff).isEmpty())
            assertEquals(KioskPlanner.ALL_MANAGED, plan.restrictionsOn + plan.restrictionsOff)
        }
    }

    @Test fun `bastion is home only while kiosk runs`() {
        assertTrue(planner.plan(single.copy(bootBehavior = BootBehavior.ALWAYS_KIOSK), true).bastionIsHome)
        assertFalse(planner.plan(single.copy(bootBehavior = BootBehavior.ALWAYS_KIOSK), false).bastionIsHome)
        assertFalse(planner.plan(single.copy(bootBehavior = BootBehavior.RESTORE_PREVIOUS), false).bastionIsHome)
        assertFalse(planner.plan(single.copy(bootBehavior = BootBehavior.OFF), false).bastionIsHome)
    }

    @Test fun `off plan hands home to the recorded launcher`() {
        val launcher = "com.sec.android.app.launcher/com.android.launcher3.Launcher"
        assertEquals(launcher, planner.plan(single, false, previousLauncher = launcher).launcherHome)
        assertNull(planner.plan(single, true, previousLauncher = launcher).launcherHome)
        assertNull(planner.plan(single, false).launcherHome)
        assertNull(planner.plan(single, false, previousLauncher = "$self/x.Home").launcherHome)
        assertNull(planner.plan(single, false, previousLauncher = "no-slash").launcherHome)
        assertNull(planner.plan(single, false, previousLauncher = "/x.Home").launcherHome)
    }

    @Test fun `knox plan is empty unless knox is ready`() {
        assertEquals(KnoxPlan(), planner.plan(single, active = true, knoxReady = false).knox)
        val k = planner.plan(single, active = true, knoxReady = true).knox
        assertTrue(k.hideSystemBars)
        assertTrue(k.blockMultiWindow)
    }

    @Test fun `knox hides bars only in full screen`() {
        assertFalse(planner.plan(single.copy(fullScreen = false), true, knoxReady = true).knox.hideSystemBars)
    }

    @Test fun `extra packages join lock task only while active`() {
        val plan = planner.plan(single, active = true, extraPackages = listOf("com.android.documentsui"))
        assertEquals(listOf(self, "com.shop.pos", "com.android.documentsui"), plan.lockTaskPackages)
        val off = planner.plan(single, active = false, extraPackages = listOf("com.android.documentsui"))
        assertTrue(off.lockTaskPackages.isEmpty())
    }

    @Test fun `extra packages never duplicate bastion or allowed apps`() {
        val plan = planner.plan(single, active = true, extraPackages = listOf(self, "com.shop.pos", ""))
        assertEquals(listOf(self, "com.shop.pos"), plan.lockTaskPackages)
    }

    @Test fun `granting permissions covers the kiosk apps only while kiosk runs`() {
        val on = single.copy(
            allowedPackages = listOf("com.shop.pos", self),
            hardening = Hardening(grantAppPermissions = true),
        )
        val running = planner.plan(on, active = true)
        assertEquals(listOf("com.shop.pos"), running.permissionsGranted)
        assertTrue(running.permissionsReleased.isEmpty())

        val stopped = planner.plan(on, active = false)
        assertTrue(stopped.permissionsGranted.isEmpty())
        assertEquals(listOf("com.shop.pos"), stopped.permissionsReleased)
    }

    @Test fun `grant toggle off hands permissions back`() {
        val plan = planner.plan(single, active = true)
        assertTrue(plan.permissionsGranted.isEmpty())
        assertEquals(listOf("com.shop.pos"), plan.permissionsReleased)
    }

    @Test fun `an app taken off the list is released by every plan`() {
        val granting = single.copy(hardening = Hardening(grantAppPermissions = true))
        val before = setOf("com.old.app", "com.shop.pos")

        val running = planner.plan(granting, active = true, previouslyGranted = before)
        assertEquals(listOf("com.shop.pos"), running.permissionsGranted)
        assertEquals(listOf("com.old.app"), running.permissionsReleased)

        val toggledOff = planner.plan(single, active = true, previouslyGranted = before)
        assertTrue(toggledOff.permissionsGranted.isEmpty())
        assertEquals(listOf("com.shop.pos", "com.old.app"), toggledOff.permissionsReleased)

        val stopped = planner.plan(granting, active = false, previouslyGranted = before)
        assertTrue(stopped.permissionsGranted.isEmpty())
        assertEquals(listOf("com.shop.pos", "com.old.app"), stopped.permissionsReleased)
    }

    @Test fun `bastion's own grants are never released`() {
        val plan = planner.plan(single, active = false, previouslyGranted = setOf(self))
        assertEquals(listOf("com.shop.pos"), plan.permissionsReleased)
    }

    // --- 009 T012: Bastion's own notification permission (research R3) ---

    private val selfNotifications = PermissionGrant(self, Permission.POST_NOTIFICATIONS)

    @Test fun `the permission constant mirrors the platform value`() {
        assertEquals(android.Manifest.permission.POST_NOTIFICATIONS, Permission.POST_NOTIFICATIONS)
    }

    @Test fun `the on plan grants bastion notifications when the shade exit is on`() {
        val plan = KioskPlanner(self, sdkInt = 33).plan(single.copy(shadeExit = true), active = true)
        assertEquals(listOf(selfNotifications), plan.grants)
        assertEquals(listOf(selfNotifications), planner.plan(single.copy(shadeExit = true), active = true).grants)
    }

    @Test fun `no grant without the shade exit, below API 33, or with kiosk off`() {
        assertTrue(KioskPlanner(self, sdkInt = 36).plan(single, active = true).grants.isEmpty())
        assertTrue(KioskPlanner(self, sdkInt = 32).plan(single.copy(shadeExit = true), active = true).grants.isEmpty())
        assertTrue(KioskPlanner(self, sdkInt = 28).plan(single.copy(shadeExit = true), active = true).grants.isEmpty())
        assertTrue(KioskPlanner(self, sdkInt = 36).plan(single.copy(shadeExit = true), active = false).grants.isEmpty())
    }

    @Test fun `the self grant is separate from the kiosk apps' permission grants`() {
        val plan = planner.plan(
            single.copy(shadeExit = true, hardening = Hardening(grantAppPermissions = true)),
            active = true,
        )
        assertEquals(listOf("com.shop.pos"), plan.permissionsGranted)
        assertEquals(listOf(selfNotifications), plan.grants)
    }

    // --- 009 T009: the shade exit's lock task features (research R1, data-model.md PolicyPlan) ---

    private val shadeFeatures = LockTaskFeature.SYSTEM_INFO or LockTaskFeature.NOTIFICATIONS or LockTaskFeature.HOME

    @Test fun `the notifications constant mirrors the platform value`() {
        assertEquals(DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS, LockTaskFeature.NOTIFICATIONS)
    }

    @Test fun `shade exit on gives system info, notifications and home in every display setting`() {
        for (mode in KioskMode.entries) for (fs in listOf(true, false)) for (sb in listOf(true, false)) {
            val cfg = single.copy(mode = mode, fullScreen = fs, statusBar = sb, shadeExit = true)
            assertEquals("mode=$mode fs=$fs sb=$sb", shadeFeatures, planner.plan(cfg, active = true).lockTaskFeatures)
        }
    }

    @Test fun `shade exit on never enables overview, the power menu or keyguard`() {
        val f = planner.plan(single.copy(shadeExit = true), active = true).lockTaskFeatures
        assertEquals(0, f and (LockTaskFeature.OVERVIEW or LockTaskFeature.GLOBAL_ACTIONS or LockTaskFeature.KEYGUARD))
    }

    @Test fun `shade exit off keeps today's features`() {
        for (fs in listOf(true, false)) for (sb in listOf(true, false)) {
            val cfg = single.copy(fullScreen = fs, statusBar = sb)
            val expected = if (!fs && sb) LockTaskFeature.SYSTEM_INFO else LockTaskFeature.NONE
            assertEquals("fs=$fs sb=$sb", expected, planner.plan(cfg, active = true).lockTaskFeatures)
            assertEquals(expected, planner.plan(cfg.copy(shadeExit = false), active = true).lockTaskFeatures)
        }
    }

    @Test fun `the off plan is the same with or without the shade exit`() {
        for (fs in listOf(true, false)) for (sb in listOf(true, false)) {
            val cfg = single.copy(fullScreen = fs, statusBar = sb)
            val off = planner.plan(cfg, active = false)
            assertEquals(off, planner.plan(cfg.copy(shadeExit = true), active = false))
            assertEquals(LockTaskFeature.NONE, off.lockTaskFeatures)
        }
    }

    @Test fun `the shade exit leaves the status bar disable flag alone`() {
        for (active in listOf(true, false)) {
            assertEquals(
                planner.plan(single, active).statusBarDisabled,
                planner.plan(single.copy(shadeExit = true), active).statusBarDisabled,
            )
        }
        assertTrue(planner.plan(single.copy(shadeExit = true), active = true).statusBarDisabled)
    }
}
