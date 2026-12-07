package com.bastion.kiosk.appcontrol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** contracts/admin-ui.md "App control status". */
class AppControlTextTest {
    private val text = AppControlText(samsung = false, time = { "10:42" })
    private val samsung = AppControlText(samsung = true, time = { "10:42" })

    @Test fun everyFailureHasItsContractText() {
        val expected = mapOf(
            RunFailure.NO_WIFI to "Needs Wi-Fi. Will retry when Wi-Fi connects.",
            RunFailure.NETWORK_NOT_TRUSTED to "This Wi-Fi network isn't allowed for wireless debugging. Open Developer " +
                "options › Wireless debugging on this network and allow it (tick Always allow).",
            RunFailure.UNAUTHORISED to "Setup needs to be done again.",
            RunFailure.SETUP_NEEDED to "Setup needs to be done again.",
            RunFailure.DEBUGGING_DID_NOT_START to "Wireless debugging wouldn't turn on.",
            RunFailure.TIMEOUT to "The run was interrupted. Will retry when Wi-Fi next connects.",
            RunFailure.CONNECTION_LOST to "The run was interrupted. Will retry when Wi-Fi next connects.",
        )
        assertEquals(RunFailure.entries.toSet(), expected.keys)
        expected.forEach { (f, t) -> assertEquals(f.name, t, text.failure(f)) }
    }

    @Test fun setupFailuresOfferSetup() {
        assertTrue(AppControlText.needsSetup(RunFailure.UNAUTHORISED))
        assertTrue(AppControlText.needsSetup(RunFailure.SETUP_NEEDED))
        RunFailure.entries.filterNot { it == RunFailure.UNAUTHORISED || it == RunFailure.SETUP_NEEDED }
            .forEach { assertFalse(it.name, AppControlText.needsSetup(it)) }
    }

    @Test fun autoBlockerHintOnlyOnSamsung() {
        assertEquals(
            "Wireless debugging wouldn't turn on. Check that Auto Blocker is off.",
            samsung.failure(RunFailure.DEBUGGING_DID_NOT_START),
        )
        assertFalse("Auto Blocker" in text.failure(RunFailure.DEBUGGING_DID_NOT_START))
        assertFalse("Auto Blocker" in samsung.failure(RunFailure.TIMEOUT))
    }

    @Test fun everyRunStepHasWords() {
        val expected = mapOf(
            RunStep.TURNING_ON_DEBUGGING to "turning on wireless debugging",
            RunStep.CONNECTING to "connecting",
            RunStep.READING_APPS to "reading apps",
            RunStep.CLOSING to "closing apps",
            RunStep.RESTRICTING to "restricting apps",
            RunStep.RELEASING to "releasing apps",
            RunStep.TURNING_OFF_DEBUGGING to "turning off wireless debugging",
            RunStep.PAIRING to "pairing",
            RunStep.CHECKING_ACCESS to "checking access",
        )
        assertEquals(RunStep.entries.toSet(), expected.keys)
        expected.forEach { (s, t) -> assertEquals(t, AppControlText.step(s)) }
    }

    @Test fun runningLines() {
        assertEquals("Quieting apps…: closing apps", text.phase(RunPhase.Running(RunKind.QUIET, RunStep.CLOSING)))
        assertEquals("Restoring apps…: releasing apps", text.phase(RunPhase.Running(RunKind.RESTORE, RunStep.RELEASING)))
        assertEquals("Waiting for Wi-Fi to quiet apps.", text.phase(RunPhase.Waiting(RunKind.QUIET)))
        assertEquals("Waiting for Wi-Fi to restore apps.", text.phase(RunPhase.Waiting(RunKind.RESTORE)))
    }

    @Test fun lastRunLines() {
        assertEquals(
            "Quieted 12 apps at 10:42. 3 closed.",
            text.lastRun(StoredStatus(RunKind.QUIET, 5L, closed = 3, restricted = 12, owed = 12)),
        )
        assertEquals("All apps back to normal at 10:42.", text.lastRun(StoredStatus(RunKind.RESTORE, 5L)))
        assertEquals(null, text.lastRun(StoredStatus()))
    }

    @Test fun owedAndFailedAppLines() {
        assertEquals("4 apps still restricted. Bastion will retry when Wi-Fi connects.", text.owed(4))
        assertEquals("Couldn't handle: Chat, News", text.failedApps(listOf("Chat", "News")))
    }
}
