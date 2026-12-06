package com.bastion.kiosk.policy

import com.bastion.kiosk.policy.AppExits.Exit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppExitsTest {
    private val app = 10_295
    private val renderer = 99_123 // WebView isolated process: other uid

    @Test fun `crash of the app since launch counts`() =
        assertTrue(AppExits.crashed(listOf(Exit(2_000, CRASH, app)), app, 1_000))

    @Test fun `native crash and ANR count`() {
        assertTrue(AppExits.crashed(listOf(Exit(2_000, CRASH_NATIVE, app)), app, 1_000))
        assertTrue(AppExits.crashed(listOf(Exit(2_000, ANR, app)), app, 1_000))
    }

    @Test fun `crash before launch doesn't count`() =
        assertFalse(AppExits.crashed(listOf(Exit(500, CRASH, app)), app, 1_000))

    @Test fun `other reasons don't count`() =
        assertFalse(AppExits.crashed(listOf(Exit(2_000, LOW_MEMORY, app), Exit(2_100, USER_REQUESTED, app)), app, 1_000))

    @Test fun `crash of another uid doesn't count`() =
        assertFalse(AppExits.crashed(listOf(Exit(2_000, CRASH_NATIVE, renderer)), app, 1_000))

    @Test fun `no records means no crash`() = assertFalse(AppExits.crashed(emptyList(), app, 1_000))

    private companion object {
        // ApplicationExitInfo reason codes.
        const val LOW_MEMORY = 3
        const val CRASH = 4
        const val CRASH_NATIVE = 5
        const val ANR = 6
        const val USER_REQUESTED = 10
    }
}
