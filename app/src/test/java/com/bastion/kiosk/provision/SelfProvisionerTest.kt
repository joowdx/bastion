package com.bastion.kiosk.provision

import com.bastion.kiosk.provision.AllowedCommand.*
import com.bastion.kiosk.provision.Fixtures.read
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SelfProvisionerTest {
    private val shell = FakeAdbShell().apply {
        outputs[ACCOUNTS] = read("dumpsys-account-none.txt")
        outputs[USERS] = read("pm-users-one.txt")
        outputs[OWNERS] = read("dpm-owners-none.txt")
        outputs[SET_OWNER] = read("dpm-set-owner-success.txt")
    }
    private val p = SelfProvisioner(shell)
    private val step get() = p.state.value.step
    private val failure get() = p.state.value.failure

    private suspend fun pairAndFinish() {
        p.dispatch(SetupEvent.Ready)
        assertEquals(CodeResult.Paired, p.submitCode(37001, "123456"))
        p.finish(40001)
    }

    // US1

    @Test fun happyPath() = runTest {
        pairAndFinish()
        assertEquals(SetupStep.Done, step)
        assertEquals(listOf("pair:37001:123456", "connect:40001", "ACCOUNTS", "USERS", "OWNERS", "SET_OWNER", "GRANT_EXIT_INFO"), shell.calls)
    }

    @Test fun wrongCodeThenRightCodeWithoutStartingOver() = runTest {
        p.dispatch(SetupEvent.Ready)
        shell.pairError = PairingRejected()
        assertEquals(CodeResult.Failed(SetupFailure.WrongCode), p.submitCode(37001, "000000"))
        assertEquals(SetupStep.Failed, step)
        shell.pairError = null
        assertEquals(CodeResult.Paired, p.submitCode(37001, "123456"))
        assertEquals(SetupStep.Connect, step)
    }

    @Test fun invalidCodeNeverReachesPair() = runTest {
        p.dispatch(SetupEvent.Ready)
        listOf("12345", "1234567", "12a456", "", "      ").forEach {
            assertEquals(it, CodeResult.Invalid, p.submitCode(37001, it))
        }
        assertTrue(shell.calls.isEmpty())
        assertEquals(SetupStep.Pair, step)
    }

    @Test fun codeWithSpacesIsAccepted() = runTest {
        p.dispatch(SetupEvent.Ready)
        assertEquals(CodeResult.Paired, p.submitCode(37001, " 123 456 "))
        assertEquals("pair:37001:123456", shell.calls.single())
    }

    @Test fun codeArrivingInPrepareAfterProcessRestartStillPairs() = runTest {
        assertEquals(CodeResult.Paired, p.submitCode(37001, "123456"))
        assertEquals(SetupStep.Connect, step)
    }

    // US2

    @Test fun accountsStopBeforeSetOwner() = runTest {
        shell.outputs[ACCOUNTS] = read("dumpsys-account-several.txt")
        pairAndFinish()
        assertEquals(SetupStep.Failed, step)
        assertEquals(4, (failure as SetupFailure.AccountsPresent).types.size)
        assertFalse(shell.ran(USERS))
        assertFalse(shell.ran(SET_OWNER))
    }

    @Test fun multipleUsersStopBeforeOwners() = runTest {
        shell.outputs[USERS] = read("pm-users-two.txt")
        pairAndFinish()
        assertEquals(SetupFailure.MultipleUsers(2), failure)
        assertFalse(shell.ran(OWNERS))
        assertFalse(shell.ran(SET_OWNER))
    }

    @Test fun otherOwnerStopsBeforeSetOwner() = runTest {
        shell.outputs[OWNERS] = read("dpm-owners-other.txt")
        pairAndFinish()
        assertEquals(SetupFailure.OtherDeviceOwner("com.example.mdm"), failure)
        assertFalse(shell.ran(SET_OWNER))
    }

    @Test fun alreadyOwnerIsDone() = runTest {
        shell.outputs[OWNERS] = read("dpm-owners-bastion.txt")
        pairAndFinish()
        assertEquals(SetupStep.Done, step)
        assertFalse(shell.ran(SET_OWNER))
        assertTrue(shell.ran(GRANT_EXIT_INFO))
    }

    @Test fun grantFailureStillDone() = runTest {
        shell.runErrors[GRANT_EXIT_INFO] = IOException("Stream closed.")
        pairAndFinish()
        assertEquals(SetupStep.Done, step)
    }

    @Test fun setOwnerFailureOutputsMapToVariants() = runTest {
        shell.outputs[SET_OWNER] = read("dpm-set-owner-already.txt")
        pairAndFinish()
        assertEquals(SetupFailure.OtherDeviceOwner("com.example.mdm"), failure)
    }

    @Test fun setOwnerAccountsFailureRereadsTypes() = runTest {
        shell.outputs[SET_OWNER] = read("dpm-set-owner-accounts.txt")
        var accountsRuns = 0
        val first = read("dumpsys-account-none.txt")
        val second = read("dumpsys-account-one.txt")
        val counting = object : AdbShell by shell {
            override suspend fun run(command: AllowedCommand): String {
                if (command != ACCOUNTS) return shell.run(command)
                shell.run(command)
                return if (accountsRuns++ == 0) first else second
            }
        }
        val q = SelfProvisioner(counting)
        q.dispatch(SetupEvent.Ready)
        q.submitCode(37001, "123456")
        q.finish(40001)
        assertEquals(SetupFailure.AccountsPresent(listOf("com.google")), q.state.value.failure)
    }

    @Test fun retryFromCheckRerunsOnlyChecks() = runTest {
        shell.outputs[ACCOUNTS] = read("dumpsys-account-one.txt")
        pairAndFinish()
        shell.outputs[ACCOUNTS] = read("dumpsys-account-none.txt")
        shell.calls.clear()
        p.finish(40001)
        assertEquals(SetupStep.Done, step)
        assertEquals(listOf("ACCOUNTS", "USERS", "OWNERS", "SET_OWNER", "GRANT_EXIT_INFO"), shell.calls)
    }

    @Test fun noPairingServiceFound() = runTest {
        p.dispatch(SetupEvent.Ready)
        assertEquals(CodeResult.Failed(SetupFailure.PairingServiceNotFound), p.submitCode(null, "123456"))
        assertTrue(shell.calls.isEmpty())
    }

    @Test fun noConnectServiceFound() = runTest {
        p.dispatch(SetupEvent.Ready)
        p.submitCode(37001, "123456")
        p.finish(null)
        assertEquals(SetupFailure.WirelessDebuggingOff, failure)
    }

    @Test fun connectionDropsMidChecks() = runTest {
        shell.runError = IOException("reset")
        pairAndFinish()
        assertEquals(SetupFailure.ConnectionLost, failure)
        assertFalse(shell.ran(SET_OWNER))
    }

    @Test fun keyRejectedAtConnectRetriesFromPair() = runTest {
        shell.connectError = ConnectionLost()
        pairAndFinish()
        assertEquals(SetupFailure.ConnectionLost, failure)
        p.dispatch(SetupEvent.Retry)
        assertEquals(SetupStep.Pair, step)
    }

    // US3

    @Test fun closeAfterDoneClosesShell() = runTest {
        pairAndFinish()
        p.close()
        assertTrue(shell.closed)
        assertEquals(SetupStep.Done, step)
    }

    @Test fun closeOnCancelClosesShell() = runTest {
        p.dispatch(SetupEvent.Ready)
        p.close()
        assertTrue(shell.closed)
        assertEquals(SetupStep.Cancelled, step)
    }

    @Test fun closeFromFailedClosesShell() = runTest {
        shell.outputs[ACCOUNTS] = read("dumpsys-account-one.txt")
        pairAndFinish()
        p.close()
        assertTrue(shell.closed)
    }

    @Test fun nothingReachesShellAfterClose() = runTest {
        p.dispatch(SetupEvent.Ready)
        p.close()
        shell.calls.clear()
        assertEquals(CodeResult.Ignored, p.submitCode(37001, "123456"))
        p.finish(40001)
        assertTrue(shell.calls.isEmpty())
    }
}
