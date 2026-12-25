package com.bastion.kiosk.update

import com.bastion.kiosk.update.UpdatePolicy.AUTO_CHECK_INTERVAL_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val now = 1_800_000_000_000L
    private fun v(s: String) = AppVersion.parse(s)!!

    // Owner removal (US1, FR-015)

    @Test fun removeOwnerOnlyWithKioskOff() {
        assertFalse(UpdatePolicy.mayRemoveOwner(kioskActive = true))
        assertTrue(UpdatePolicy.mayRemoveOwner(kioskActive = false))
    }

    // Checks (US3, FR-009, FR-009a)

    @Test fun autoCheckNeverWhileKioskOn() {
        assertFalse(UpdatePolicy.mayAutoCheck(kioskActive = true, now = now, lastAutoCheck = 0))
        assertFalse(UpdatePolicy.mayAutoCheck(kioskActive = true, now = now, lastAutoCheck = now - 10 * AUTO_CHECK_INTERVAL_MS))
    }

    @Test fun autoCheckAtMostOncePer24Hours() {
        assertFalse(UpdatePolicy.mayAutoCheck(false, now, lastAutoCheck = now))
        assertFalse(UpdatePolicy.mayAutoCheck(false, now, lastAutoCheck = now - AUTO_CHECK_INTERVAL_MS + 1))
        assertTrue(UpdatePolicy.mayAutoCheck(false, now, lastAutoCheck = now - AUTO_CHECK_INTERVAL_MS))
        assertTrue(UpdatePolicy.mayAutoCheck(false, now, lastAutoCheck = now - 3 * AUTO_CHECK_INTERVAL_MS))
    }

    @Test fun autoCheckWhenNeverChecked() {
        assertTrue(UpdatePolicy.mayAutoCheck(false, now, lastAutoCheck = 0))
    }

    @Test fun autoCheckWhenClockWasSetBack() {
        assertTrue(UpdatePolicy.mayAutoCheck(false, now, lastAutoCheck = now + 1000))
    }

    @Test fun manualCheckOnlyWithKioskOff() {
        assertFalse(UpdatePolicy.mayManualCheck(kioskActive = true))
        assertTrue(UpdatePolicy.mayManualCheck(kioskActive = false))
    }

    @Test fun resultDroppedWhenKioskStartedDuringCheck() {
        assertNull(UpdatePolicy.deliver("v0.4.1", kioskActiveNow = true))
        assertEquals("v0.4.1", UpdatePolicy.deliver("v0.4.1", kioskActiveNow = false))
    }

    // Install (US4, FR-009a, FR-010)

    @Test fun installNeverWhileKioskOn() {
        assertFalse(UpdatePolicy.mayInstall(kioskActive = true, offered = v("0.4.1"), installed = v("0.4.0")))
    }

    @Test fun installOnlyNewer() {
        assertTrue(UpdatePolicy.mayInstall(false, v("0.4.1"), v("0.4.0")))
        assertFalse(UpdatePolicy.mayInstall(false, v("0.4.0"), v("0.4.0")))
        assertFalse(UpdatePolicy.mayInstall(false, v("0.3.9"), v("0.4.0")))
    }

    @Test fun anyReleaseIsNewerThanADevelopmentBuild() {
        assertTrue(UpdatePolicy.mayInstall(false, v("0.0.1"), installed = null))
    }

    // Free space: the install session keeps a second copy of the package

    @Test fun downloadNeedsRoomForTwoCopies() {
        assertTrue(UpdatePolicy.hasSpace(downloadBytes = 14, freeBytes = 28))
        assertFalse(UpdatePolicy.hasSpace(downloadBytes = 14, freeBytes = 27))
        assertFalse(UpdatePolicy.hasSpace(downloadBytes = 14, freeBytes = 0))
    }

    @Test fun unknownSizeSkipsTheSpaceCheck() {
        assertTrue(UpdatePolicy.hasSpace(downloadBytes = -1, freeBytes = 0))
    }
}
