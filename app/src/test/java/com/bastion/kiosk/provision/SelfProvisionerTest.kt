package com.bastion.kiosk.provision

import com.bastion.kiosk.appcontrol.FakeRestrictionStore
import com.bastion.kiosk.appcontrol.FakeSecureSettings
import com.bastion.kiosk.appcontrol.RunFailure
import com.bastion.kiosk.appcontrol.SavedValue
import com.bastion.kiosk.appcontrol.SecureSettings.Companion.ADB_ALLOWED_CONNECTION_TIME
import com.bastion.kiosk.appcontrol.SecureSettings.Companion.ADB_WIFI_ENABLED
import com.bastion.kiosk.appcontrol.StoredStatus
import com.bastion.kiosk.provision.AllowedCommand.*
import com.bastion.kiosk.provision.Fixtures.read
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        assertEquals(listOf("pair:37001:123456", "connect:40001", "ACCOUNTS", "USERS", "OWNERS", "SET_OWNER", "GRANT_EXIT_INFO", "GRANT_SECURE_SETTINGS"), shell.calls)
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
            override suspend fun run(command: ShellCommand): String {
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
        assertEquals(listOf("ACCOUNTS", "USERS", "OWNERS", "SET_OWNER", "GRANT_EXIT_INFO", "GRANT_SECURE_SETTINGS"), shell.calls)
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

    // --- 006 US3: grant, timeout, debugging put back, app-control mode ---

    private val log = mutableListOf<String>()
    private val settings = FakeSecureSettings(log = log).apply {
        values[ADB_WIFI_ENABLED] = "0"
        values[ADB_ALLOWED_CONNECTION_TIME] = "604800000"
    }
    private val records = FakeRestrictionStore(log)

    private fun provisioner(mode: SetupMode) = SelfProvisioner(shell, mode = mode, settings = settings, records = records)

    private suspend fun SelfProvisioner.pairAndFinish() {
        dispatch(SetupEvent.Ready)
        // The admin turns Wireless debugging on during Prepare.
        settings.values[ADB_WIFI_ENABLED] = "1"
        assertEquals(CodeResult.Paired, submitCode(37001, "123456"))
        finish(40001)
    }

    @Test fun grantSecureSettingsRunsAfterSetOwner() = runTest {
        provisioner(SetupMode.OWNER).pairAndFinish()
        val calls = shell.calls
        assertTrue(calls.indexOf("GRANT_SECURE_SETTINGS") > calls.indexOf("SET_OWNER"))
    }

    @Test fun grantSecureSettingsRunsWhenAlreadyOwner() = runTest {
        shell.outputs[OWNERS] = read("dpm-owners-bastion.txt")
        val q = provisioner(SetupMode.OWNER)
        q.pairAndFinish()
        assertEquals(SetupStep.Done, q.state.value.step)
        assertTrue(shell.ran(GRANT_SECURE_SETTINGS))
    }

    @Test fun ownerModeGrantFailureStillDone() = runTest {
        shell.runErrors[GRANT_SECURE_SETTINGS] = IOException("Stream closed.")
        val q = provisioner(SetupMode.OWNER)
        q.pairAndFinish()
        assertEquals(SetupStep.Done, q.state.value.step)
    }

    @Test fun appControlModeRunsOnlyTheGrantAfterConnect() = runTest {
        val q = provisioner(SetupMode.APP_CONTROL)
        q.pairAndFinish()
        assertEquals(SetupStep.Done, q.state.value.step)
        assertEquals(listOf("pair:37001:123456", "connect:40001", "GRANT_SECURE_SETTINGS"), shell.calls)
    }

    @Test fun appControlGrantOutputFailsAtGrantAndRetriesThere() = runTest {
        shell.outputs[GRANT_SECURE_SETTINGS] = "Exception occurred while executing 'grant':\njava.lang.SecurityException"
        val q = provisioner(SetupMode.APP_CONTROL)
        q.pairAndFinish()
        assertEquals(SetupFailure.GrantFailed, q.state.value.failure)
        assertEquals(SetupStep.Grant, q.state.value.failedFrom)
        shell.outputs[GRANT_SECURE_SETTINGS] = ""
        shell.calls.clear()
        q.finish(40001)
        assertEquals(SetupStep.Done, q.state.value.step)
        assertEquals(listOf("GRANT_SECURE_SETTINGS"), shell.calls)
    }

    @Test fun appControlGrantWithoutPermissionFails() = runTest {
        settings.writable = false
        val q = provisioner(SetupMode.APP_CONTROL)
        q.pairAndFinish()
        assertEquals(SetupFailure.GrantFailed, q.state.value.failure)
    }

    @Test fun timeoutSetToZeroAfterSavingEarlierValue() = runTest {
        provisioner(SetupMode.APP_CONTROL).pairAndFinish()
        assertEquals("0", settings.values[ADB_ALLOWED_CONNECTION_TIME])
        assertEquals(SavedValue("604800000"), records.connectionTime)
        val saved = log.indexOf("connectionTime SavedValue(value=604800000)")
        val put = log.indexOf("put $ADB_ALLOWED_CONNECTION_TIME=0")
        assertTrue(saved in 0 until put)
    }

    @Test fun timeoutUnsetIsSavedAsUnset() = runTest {
        settings.values.remove(ADB_ALLOWED_CONNECTION_TIME)
        provisioner(SetupMode.OWNER).pairAndFinish()
        assertEquals(SavedValue(null), records.connectionTime)
    }

    @Test fun redoingSetupKeepsTheFirstSavedTimeout() = runTest {
        records.connectionTime = SavedValue("604800000")
        settings.values[ADB_ALLOWED_CONNECTION_TIME] = "0"
        provisioner(SetupMode.APP_CONTROL).pairAndFinish()
        assertEquals(SavedValue("604800000"), records.connectionTime)
    }

    @Test fun debuggingPutBackAtDone() = runTest {
        val q = provisioner(SetupMode.APP_CONTROL)
        q.pairAndFinish()
        assertEquals(SetupStep.Done, q.state.value.step)
        assertEquals("0", settings.values[ADB_WIFI_ENABLED])
        assertTrue(log.last() == "put $ADB_WIFI_ENABLED=0")
    }

    @Test fun debuggingLeftOnWhenItWasOnAtPrepare() = runTest {
        settings.values[ADB_WIFI_ENABLED] = "1"
        provisioner(SetupMode.OWNER).pairAndFinish()
        assertEquals("1", settings.values[ADB_WIFI_ENABLED])
        assertFalse(log.any { it.startsWith("put $ADB_WIFI_ENABLED") })
    }

    @Test fun appControlSetupClearsAStoredUnauthorisedFailure() = runTest {
        records.status.value = StoredStatus(failure = RunFailure.UNAUTHORISED)
        provisioner(SetupMode.APP_CONTROL).pairAndFinish()
        assertNull(records.status.value.failure)
    }

    @Test fun doneKeepsTheShellsKeyUntilClose() = runTest {
        val q = provisioner(SetupMode.APP_CONTROL)
        q.pairAndFinish()
        // The stored key is never discarded by the provisioner (research R3); only the connection closes.
        assertFalse(shell.closed)
        q.close()
        assertTrue(shell.closed)
        assertEquals(SetupStep.Done, q.state.value.step)
    }
}
