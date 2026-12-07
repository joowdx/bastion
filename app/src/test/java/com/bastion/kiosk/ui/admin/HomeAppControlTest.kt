package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.appcontrol.AppControlSetup
import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.appcontrol.RunFailure
import com.bastion.kiosk.appcontrol.RunKind
import com.bastion.kiosk.appcontrol.RunPhase
import com.bastion.kiosk.appcontrol.RunProgress
import com.bastion.kiosk.appcontrol.RunStep
import com.bastion.kiosk.appcontrol.StoredStatus
import com.bastion.kiosk.config.Hardening
import org.junit.Assert.assertEquals
import org.junit.Test

/** 008 data-model.md HomeAppControl variants and priority; spec US1. */
class HomeAppControlTest {
    private val text = AppControlText(samsung = false, time = { "10:42" })
    private val ready = AppControlSetup(canWriteSecureSettings = true, hasKey = true, needsRepair = false)
    private val notSetUp = AppControlSetup(canWriteSecureSettings = true, hasKey = false, needsRepair = false)
    private val quietOn = Hardening(quietOtherApps = true)
    private val none = Hardening(
        blockSafeBoot = false, blockFactoryReset = false, keepScreenOn = false, quietOtherApps = false,
        noAnimations = false,
    )
    private val running = RunPhase.Running(RunKind.QUIET, RunStep.CLOSING)
    private val failed = StoredStatus(RunKind.QUIET, 5L, owed = 3, failure = RunFailure.TIMEOUT)

    private fun of(
        phase: RunPhase = RunPhase.Idle,
        status: StoredStatus = StoredStatus(),
        active: Boolean = true,
        setup: AppControlSetup = ready,
        hardening: Hardening = quietOn,
    ) = HomeAppControl.of(phase, status, active, setup, hardening, text)

    @Test fun runningBeatsEverything() {
        assertEquals(
            HomeAppControl.Running(RunProgress.of(RunKind.QUIET, RunStep.CLOSING)),
            of(running, failed, active = false, setup = notSetUp),
        )
    }

    @Test fun waitingBeatsWarning() {
        assertEquals(HomeAppControl.Waiting(RunKind.RESTORE), of(RunPhase.Waiting(RunKind.RESTORE), failed, active = false))
    }

    @Test fun failureBeatsOwed() {
        assertEquals(HomeAppControl.Warning(text.failure(RunFailure.TIMEOUT)), of(status = failed, active = false))
    }

    @Test fun owedShowsOnlyWhenKioskIsOff() {
        val owed = StoredStatus(RunKind.RESTORE, 5L, owed = 4)
        assertEquals(HomeAppControl.Warning(text.owed(4)), of(status = owed, active = false))
        assertEquals(HomeAppControl.None, of(status = owed, active = true))
    }

    @Test fun setupNeededOnlyWithQuietOnAndSupported() {
        assertEquals(HomeAppControl.Warning(text.setupAgain()), of(setup = notSetUp))
        assertEquals(HomeAppControl.None, of(setup = notSetUp, hardening = quietOn.copy(quietOtherApps = false)))
        assertEquals(HomeAppControl.None, of(setup = notSetUp.copy(supported = false)))
    }

    @Test fun setupFailuresGiveTheSetupText() {
        listOf(RunFailure.UNAUTHORISED, RunFailure.SETUP_NEEDED).forEach {
            assertEquals(HomeAppControl.Warning(text.setupAgain()), of(status = StoredStatus(RunKind.QUIET, failure = it)))
        }
    }

    @Test fun idleWithNothingToReportIsNone() {
        assertEquals(HomeAppControl.None, of())
        assertEquals(HomeAppControl.None, of(active = false, hardening = none, setup = AppControlSetup.NOT_READY))
        assertEquals(HomeAppControl.None, of(status = StoredStatus(RunKind.QUIET, 5L, owed = 292)))
    }

    @Test fun everyWarningOpensHardening() {
        listOf(of(status = failed), of(setup = notSetUp), of(status = StoredStatus(owed = 1), active = false)).forEach {
            assertEquals(AdminCategory.HARDENING, (it as HomeAppControl.Warning).opens)
        }
    }
}
