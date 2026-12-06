package com.bastion.kiosk.provision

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
 */
class SelfProvisioner(
    private val shell: AdbShell,
    private val ownPackage: String = OWN_PACKAGE,
) {
    private val _state = MutableStateFlow(SetupState())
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
        if (now.step == SetupStep.Failed && now.failure?.retryFrom == SetupStep.Check) dispatch(SetupEvent.Retry)
        try {
            if (state.value.step == SetupStep.Connect) {
                if (connectPort == null) return@withLock fail(SetupFailure.WirelessDebuggingOff)
                shell.connect(connectPort)
                dispatch(SetupEvent.Connected)
            }
            if (state.value.step != SetupStep.Check) return@withLock
            runChecksAndProvision()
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
            return dispatch(SetupEvent.AlreadyOwner)
        }
        if (owner != null) return fail(SetupFailure.OtherDeviceOwner(owner))
        dispatch(SetupEvent.ChecksPassed)
        when (val result = DeviceChecks.parseSetOwner(shell.run(AllowedCommand.SET_OWNER))) {
            SetOwnerResult.Provisioned -> {
                grantExitInfo()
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

        /** Exactly 6 digits after trimming (spaces inside are allowed and dropped), else null. */
        fun normalizeCode(code: String): String? =
            code.filterNot { it.isWhitespace() }.takeIf { it.length == 6 && it.all(Char::isDigit) }
    }
}
