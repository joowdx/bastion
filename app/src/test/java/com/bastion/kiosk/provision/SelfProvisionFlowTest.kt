package com.bastion.kiosk.provision

import com.bastion.kiosk.provision.SelfProvisionFlow.reduce
import com.bastion.kiosk.provision.SetupEvent.*
import com.bastion.kiosk.provision.SetupStep.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelfProvisionFlowTest {
    private fun at(step: SetupStep) = SetupState(step)

    @Test fun forwardPath() {
        var s = SetupState()
        listOf(Ready to Pair, Paired to Connect, Connected to Check, ChecksPassed to Provision, Provisioned to Done)
            .forEach { (e, expected) -> s = reduce(s, e); assertEquals(expected, s.step) }
    }

    @Test fun alreadyOwnerFromCheckIsDone() = assertEquals(Done, reduce(at(Check), AlreadyOwner).step)

    @Test fun eventsForOtherStepsAreIgnored() {
        assertEquals(at(Prepare), reduce(at(Prepare), Paired))
        assertEquals(at(Pair), reduce(at(Pair), Provisioned))
        assertEquals(at(Connect), reduce(at(Connect), ChecksPassed))
        assertEquals(at(Check), reduce(at(Check), Retry))
    }

    @Test fun failRecordsStepAndFailure() {
        val s = reduce(at(Check), Fail(SetupFailure.AccountsPresent(listOf("com.google"))))
        assertEquals(Failed, s.step)
        assertEquals(Check, s.failedFrom)
        assertEquals(SetupFailure.AccountsPresent(listOf("com.google")), s.failure)
    }

    @Test fun retryGoesToEachVariantsRetryStep() {
        val expected = mapOf(
            SetupFailure.AccountsPresent(listOf("a")) to Check,
            SetupFailure.MultipleUsers(2) to Check,
            SetupFailure.OtherDeviceOwner("x") to Check,
            SetupFailure.NoWifi to Prepare,
            SetupFailure.PairingServiceNotFound to Pair,
            SetupFailure.WrongCode to Pair,
            SetupFailure.WirelessDebuggingOff to Prepare,
            SetupFailure.ConnectionLost to Pair,
            SetupFailure.NotificationsDenied to Prepare,
            SetupFailure.Unknown("boom") to Check,
        )
        expected.forEach { (failure, step) ->
            val s = reduce(reduce(at(Provision), Fail(failure)), Retry)
            assertEquals(failure.toString(), step, s.step)
            assertNull(s.failure)
        }
    }

    @Test fun cancelFromEveryNonTerminalStep() {
        listOf(Prepare, Pair, Connect, Check, Provision, Failed).forEach {
            assertEquals(Cancelled, reduce(at(it), Cancel).step)
        }
    }

    @Test fun terminalStepsNeverChange() {
        listOf(Done, Cancelled).forEach { t ->
            listOf(Ready, Paired, Retry, Cancel, Fail(SetupFailure.WrongCode)).forEach { e ->
                assertEquals(at(t), reduce(at(t), e))
            }
        }
    }

    @Test fun failWhileFailedKeepsOrigin() {
        val s = reduce(reduce(at(Pair), Fail(SetupFailure.WrongCode)), Fail(SetupFailure.NoWifi))
        assertEquals(Pair, s.failedFrom)
        assertEquals(SetupFailure.NoWifi, s.failure)
    }

    // --- 006 app-control mode (contracts/admin-ui.md "Set up app control") ---

    private fun app(step: SetupStep) = SetupState(step, mode = SetupMode.APP_CONTROL)

    @Test fun appControlForwardPathHasGrantAndNoChecks() {
        var s = SetupState(mode = SetupMode.APP_CONTROL)
        listOf(Ready to Pair, Paired to Connect, Connected to Grant, Granted to Done)
            .forEach { (e, expected) -> s = reduce(s, e); assertEquals(expected, s.step) }
        assertEquals(SetupMode.APP_CONTROL, s.mode)
    }

    @Test fun appControlIgnoresCheckAndProvisionEvents() {
        assertEquals(app(Grant), reduce(app(Grant), ChecksPassed))
        assertEquals(app(Grant), reduce(app(Grant), Provisioned))
        assertEquals(app(Grant), reduce(app(Grant), AlreadyOwner))
    }

    @Test fun ownerModeIgnoresGranted() = assertEquals(at(Check), reduce(at(Check), Granted))

    @Test fun appControlFailureAtGrantRetriesFromGrant() {
        val failed = reduce(app(Grant), Fail(SetupFailure.GrantFailed))
        assertEquals(Failed, failed.step)
        assertEquals(Grant, failed.failedFrom)
        assertEquals(app(Grant), reduce(failed, Retry))
    }

    @Test fun appControlUnknownFailureRetriesFromGrantNotCheck() {
        val failed = reduce(app(Grant), Fail(SetupFailure.Unknown("x")))
        assertEquals(app(Grant), reduce(failed, Retry))
    }

    @Test fun appControlKeepsModeThroughPairingRetry() {
        val failed = reduce(app(Pair), Fail(SetupFailure.WrongCode))
        assertEquals(app(Pair), reduce(failed, Retry))
    }
}
