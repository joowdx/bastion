package com.bastion.kiosk.provision

import com.bastion.kiosk.appcontrol.RestrictionStore
import com.bastion.kiosk.appcontrol.SavedValue
import com.bastion.kiosk.appcontrol.SecureSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Outcome of handing a pairing code to [SelfProvisioner.submitCode]. */
sealed interface CodeResult {
    /** Not exactly 6 digits; nothing was sent (data-model.md Validation rules). */
    data object Invalid : CodeResult
    data object Paired : CodeResult
    data class Failed(val failure: SetupFailure) : CodeResult
    /** The attempt is not waiting for a code (already paired, finished or closed). */
    data object Ignored : CodeResult
}

/**
 * Runs one setup attempt over an [AdbShell]: pair, connect, read-only checks, then
 * `dpm set-device-owner` (contracts/adb-commands.md). Owns the [SetupState].
 *
 * 006: after device owner (or, in [SetupMode.APP_CONTROL], right after connect) it grants
 * `WRITE_SECURE_SETTINGS`, turns the adb authorisation timeout off (saving the earlier value
 * first, research R2) and at Done puts Wireless debugging back to how it was at Prepare.
 * [settings] and [records] are null in tests that don't cover 006.
 */
class SelfProvisioner(
    private val shell: AdbShell,
    private val ownPackage: String = OWN_PACKAGE,
    val mode: SetupMode = SetupMode.OWNER,
    private val settings: SecureSettings? = null,
    private val records: RestrictionStore? = null,
) {
    private val _state = MutableStateFlow(SetupState(mode = mode))

    /** `adb_wifi_enabled` when the attempt opened (Prepare), put back at Done. */
    private val debuggingAtPrepare: String? = settings?.get(SecureSettings.ADB_WIFI_ENABLED)
    val state: StateFlow<SetupState> = _state.asStateFlow()
    private val mutex = Mutex()
    @Volatile private var closed = false

    fun dispatch(event: SetupEvent) = _state.update { SelfProvisionFlow.reduce(it, event) }

    private fun fail(failure: SetupFailure) = dispatch(SetupEvent.Fail(failure))

    /** Pairs with [port] using [code]. [port] is null when no pairing service was found. */
    suspend fun submitCode(port: Int?, code: String): CodeResult = mutex.withLock {
        val digits = normalizeCode(code) ?: return CodeResult.Invalid
        if (closed) return CodeResult.Ignored
        val now = state.value
        if (now.step == SetupStep.Failed && now.failure?.retryFrom == SetupStep.Pair) dispatch(SetupEvent.Retry)
        if (state.value.step == SetupStep.Prepare) dispatch(SetupEvent.Ready)
        if (state.value.step != SetupStep.Pair) return CodeResult.Ignored
        if (port == null) return failed(SetupFailure.PairingServiceNotFound)
        try {
            shell.pair(port, digits)
            dispatch(SetupEvent.Paired)
            CodeResult.Paired
        } catch (e: CancellationException) {
            throw e
        } catch (_: PairingRejected) {
            failed(SetupFailure.WrongCode)
        } catch (_: IOException) {
            failed(SetupFailure.PairingServiceNotFound)
        } catch (e: Exception) {
            failed(SetupFailure.Unknown(DeviceChecks.redactNames(e.message ?: e.javaClass.simpleName)))
        }
    }

    /**
     * Connects to [connectPort] (null when no connect service was found), runs the checks and
     * requests device owner. Also used for "Try again" after a failure that retries from Check.
     */
    suspend fun finish(connectPort: Int?) = mutex.withLock {
        if (closed) return@withLock
        val now = state.value
        if (now.step == SetupStep.Failed && now.retryStep in AFTER_CONNECT) dispatch(SetupEvent.Retry)
        try {
            if (state.value.step == SetupStep.Connect) {
                if (connectPort == null) return@withLock fail(SetupFailure.WirelessDebuggingOff)
                shell.connect(connectPort)
                dispatch(SetupEvent.Connected)
            }
            when (state.value.step) {
                SetupStep.Check -> runChecksAndProvision()
                SetupStep.Grant -> runGrant()
                else -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            fail(SetupFailure.ConnectionLost)
        }
    }

    private suspend fun runChecksAndProvision() {
        val types = DeviceChecks.parseAccountTypes(shell.run(AllowedCommand.ACCOUNTS))
        if (types.isNotEmpty()) return fail(SetupFailure.AccountsPresent(types))
        val users = DeviceChecks.parseUserCount(shell.run(AllowedCommand.USERS))
        if (users > 1) return fail(SetupFailure.MultipleUsers(users))
        val owner = DeviceChecks.parseDeviceOwner(shell.run(AllowedCommand.OWNERS))
        if (owner == ownPackage) {
            grantExitInfo()
            setUpAppControl()
            putDebuggingBack()
            return dispatch(SetupEvent.AlreadyOwner)
        }
        if (owner != null) return fail(SetupFailure.OtherDeviceOwner(owner))
        dispatch(SetupEvent.ChecksPassed)
        when (val result = DeviceChecks.parseSetOwner(shell.run(AllowedCommand.SET_OWNER))) {
            SetOwnerResult.Provisioned -> {
                grantExitInfo()
                setUpAppControl()
                putDebuggingBack()
                dispatch(SetupEvent.Provisioned)
            }
            SetOwnerResult.AccountsBlocked ->
                fail(SetupFailure.AccountsPresent(DeviceChecks.parseAccountTypes(shell.run(AllowedCommand.ACCOUNTS))))
            is SetOwnerResult.Failed -> fail(result.failure)
        }
    }

    /**
     * Lets Bastion read how the pinned app exited, so a Back close isn't taken for a crash
     * (FR-016a). Best effort: setup succeeds without it.
     */
    private suspend fun grantExitInfo() {
        try {
            shell.run(AllowedCommand.GRANT_EXIT_INFO)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** App-control mode: the grant must succeed; failure retries from Grant. */
    private suspend fun runGrant() {
        if (!setUpAppControl()) return fail(SetupFailure.GrantFailed)
        records?.clearFailure()
        putDebuggingBack()
        dispatch(SetupEvent.Granted)
    }

    /**
     * Grants `WRITE_SECURE_SETTINGS` (006 contracts/adb-commands.md), then turns the adb
     * authorisation timeout off. True when the permission is in place. In owner mode this is
     * best effort: device owner succeeds without it, and "Set up app control" can finish later.
     */
    private suspend fun setUpAppControl(): Boolean {
        val output = try {
            shell.run(AllowedCommand.GRANT_SECURE_SETTINGS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (mode == SetupMode.APP_CONTROL) throw e
            return false
        } catch (_: Exception) {
            return false
        }
        val s = settings ?: return output.isBlank()
        if (output.isNotBlank() || !s.canWrite()) return false
        turnOffAuthorisationTimeout(s)
        return true
    }

    /** research R2: save the earlier value once (a redone setup keeps the first), then write 0. */
    private suspend fun turnOffAuthorisationTimeout(s: SecureSettings) {
        val store = records ?: return
        if (store.previousConnectionTime() == null) {
            store.setPreviousConnectionTime(SavedValue(s.get(SecureSettings.ADB_ALLOWED_CONNECTION_TIME)))
        }
        s.put(SecureSettings.ADB_ALLOWED_CONNECTION_TIME, NEVER_EXPIRE)
    }

    /** Done: Wireless debugging goes back to how it was at Prepare (contracts/admin-ui.md). */
    private fun putDebuggingBack() {
        val s = settings ?: return
        if (debuggingAtPrepare == ON || !s.canWrite()) return
        if (s.get(SecureSettings.ADB_WIFI_ENABLED) == ON) s.put(SecureSettings.ADB_WIFI_ENABLED, OFF)
    }

    /** Ends the attempt: cancels it if still running and closes the connection (FR-011). */
    fun close() {
        closed = true
        dispatch(SetupEvent.Cancel)
        shell.close()
    }

    private fun failed(failure: SetupFailure): CodeResult {
        fail(failure)
        return CodeResult.Failed(failure)
    }

    companion object {
        const val OWN_PACKAGE = "com.bastion.kiosk"
        private const val ON = "1"
        private const val OFF = "0"
        private const val NEVER_EXPIRE = "0"
        private val AFTER_CONNECT = setOf(SetupStep.Check, SetupStep.Grant)

        /** Exactly 6 digits after trimming (spaces inside are allowed and dropped), else null. */
        fun normalizeCode(code: String): String? =
            code.filterNot { it.isWhitespace() }.takeIf { it.length == 6 && it.all(Char::isDigit) }
    }
}
