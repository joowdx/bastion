package com.bastion.kiosk.appcontrol

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Wireless debugging watchdog (006 research R9). */
class DebuggingOffDueTest {
    private val now = 1_000_000L

    @Test fun `not due while a run may still be going`() {
        assertFalse(AppControl.debuggingOffDue(since = now, now = now))
        assertFalse(AppControl.debuggingOffDue(since = now - 44_999, now = now))
    }

    @Test fun `due once every run has ended`() {
        assertTrue(AppControl.debuggingOffDue(since = now - 45_000, now = now))
    }

    @Test fun `due when the clock went back past the start`() {
        assertTrue(AppControl.debuggingOffDue(since = now + 1, now = now))
        assertTrue(AppControl.debuggingOffDue(since = now + 365 * 24 * 60 * 60_000L, now = now))
    }
}
