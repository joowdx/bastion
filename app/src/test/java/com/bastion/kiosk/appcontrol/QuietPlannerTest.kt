package com.bastion.kiosk.appcontrol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** data-model.md QuietInputs → QuietPlan. */
class QuietPlannerTest {
    private val self = "com.bastion.kiosk"
    private val installed = setOf(self, "com.shop.menu", "com.example.chat", "com.example.news", "com.example.mail", "com.android.systemui")
    private val base = QuietInputs(
        active = true,
        quietOtherApps = true,
        noAnimations = false,
        ready = true,
        installed = installed,
        running = setOf(self, "com.shop.menu", "com.example.chat", "com.android.systemui"),
        kioskPackages = setOf("com.shop.menu"),
        protectedPackages = setOf("com.android.systemui"),
        self = self,
        recorded = emptyMap(),
        modes = mapOf(
            "com.example.chat" to AppOpMode.DEFAULT,
            "com.example.news" to AppOpMode.ALLOW,
            "com.example.mail" to AppOpMode.IGNORE,
        ),
        animationsSaved = false,
    )

    private fun plan(i: QuietInputs = base) = QuietPlanner.plan(i)

    // --- quiet path (T023) ---

    @Test fun stopCoversOnlyRunningQuietSetApps() = assertEquals(setOf("com.example.chat"), plan().stop)

    @Test fun restrictSkipsAppsAlreadyIgnore() = assertEquals(setOf("com.example.chat", "com.example.news"), plan().restrict)

    @Test fun restrictSkipsRecordedApps() {
        val p = plan(base.copy(recorded = mapOf("com.example.news" to AppOpMode.ALLOW)))
        assertEquals(setOf("com.example.chat"), p.restrict)
        assertTrue(p.release.isEmpty())
    }

    @Test fun restrictSkipsAppsWhoseModeIsUnknown() {
        val p = plan(base.copy(modes = base.modes - "com.example.news"))
        assertEquals(setOf("com.example.chat"), p.restrict)
    }

    @Test fun selfKioskAndProtectedAreNeverTouched() {
        val p = plan()
        listOf(self, "com.shop.menu", "com.android.systemui").forEach {
            assertFalse(it in p.stop); assertFalse(it in p.restrict)
        }
    }

    @Test fun settingOffGivesEmptyQuietPlan() {
        val p = plan(base.copy(quietOtherApps = false))
        assertTrue(p.stop.isEmpty()); assertTrue(p.restrict.isEmpty()); assertFalse(p.needsAdb)
    }

    @Test fun notReadyGivesEmptyQuietPlan() {
        val p = plan(base.copy(ready = false))
        assertTrue(p.stop.isEmpty()); assertTrue(p.restrict.isEmpty()); assertFalse(p.needsAdb)
    }

    @Test fun quietSetIsExposed() = assertEquals(setOf("com.example.chat", "com.example.news", "com.example.mail"), plan().quietSet)

    @Test fun animationsOnlyChangeNeedsNoAdb() {
        val p = plan(base.copy(quietOtherApps = false, noAnimations = true))
        assertEquals(AnimationAction.OFF, p.animations)
        assertFalse(p.needsAdb)
    }

    @Test fun animationsRestoreWhenSavedAndNotWanted() {
        assertEquals(AnimationAction.RESTORE, plan(base.copy(active = false, animationsSaved = true)).animations)
        assertEquals(AnimationAction.NONE, plan(base.copy(noAnimations = true, animationsSaved = true)).animations)
        assertEquals(AnimationAction.NONE, plan(base.copy(active = false)).animations)
    }

    @Test fun quietNeedsAdb() = assertTrue(plan().needsAdb)

    // --- release path (T032) ---

    private val recorded = mapOf("com.example.chat" to AppOpMode.DEFAULT, "com.example.news" to AppOpMode.ALLOW)

    @Test fun kioskOffReleasesEveryRecordedApp() {
        val p = plan(base.copy(active = false, recorded = recorded))
        assertEquals(recorded.keys, p.release)
        assertTrue(p.stop.isEmpty()); assertTrue(p.restrict.isEmpty())
        assertTrue(p.needsAdb)
    }

    @Test fun settingOffReleasesEveryRecordedApp() =
        assertEquals(recorded.keys, plan(base.copy(quietOtherApps = false, recorded = recorded)).release)

    @Test fun notReadyStillReleases() =
        assertEquals(recorded.keys, plan(base.copy(active = false, ready = false, recorded = recorded)).release)

    @Test fun appAddedToKioskIsReleased() {
        val p = plan(base.copy(recorded = recorded, kioskPackages = setOf("com.shop.menu", "com.example.news")))
        assertEquals(setOf("com.example.news"), p.release)
    }

    @Test fun appBecomingProtectedIsReleased() {
        val p = plan(base.copy(recorded = recorded, protectedPackages = setOf("com.android.systemui", "com.example.chat")))
        assertEquals(setOf("com.example.chat"), p.release)
    }

    @Test fun uninstalledRecordedAppIsDroppedNotReleased() {
        val p = plan(base.copy(active = false, recorded = recorded + ("com.example.gone" to AppOpMode.ALLOW)))
        assertEquals(setOf("com.example.gone"), p.drop)
        assertFalse("com.example.gone" in p.release)
    }

    @Test fun appsThatWereIgnoreBeforeNeverAppear() {
        val p = plan(base.copy(active = false, recorded = recorded))
        assertFalse("com.example.mail" in p.release)
        assertFalse("com.example.mail" in p.restrict)
    }

    @Test fun nothingRecordedAndOffNeedsNoAdb() = assertFalse(plan(base.copy(active = false)).needsAdb)
}
