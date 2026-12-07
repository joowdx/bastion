package com.bastion.kiosk.provision

/**
 * Steps of one setup attempt (data-model.md `SetupStep`). [Grant] is used only in
 * [SetupMode.APP_CONTROL] (006 contracts/admin-ui.md "Set up app control").
 */
enum class SetupStep { Prepare, Pair, Connect, Check, Provision, Grant, Done, Failed, Cancelled;

    val terminal: Boolean get() = this == Done || this == Cancelled
}

/** Why an attempt stopped (data-model.md `SetupFailure`). [retryFrom] is where "Try again" goes. */
sealed class SetupFailure(val retryFrom: SetupStep) {
    /** [types] are account types only, deduplicated; never account names. */
    data class AccountsPresent(val types: List<String>) : SetupFailure(SetupStep.Check)
    /** A work profile counts as a user. */
    data class MultipleUsers(val count: Int) : SetupFailure(SetupStep.Check)
    data class OtherDeviceOwner(val pkg: String?) : SetupFailure(SetupStep.Check)
    data object NoWifi : SetupFailure(SetupStep.Prepare)
    data object PairingServiceNotFound : SetupFailure(SetupStep.Pair)
    data object WrongCode : SetupFailure(SetupStep.Pair)
    data object WirelessDebuggingOff : SetupFailure(SetupStep.Prepare)
    data object ConnectionLost : SetupFailure(SetupStep.Pair)
    data object NotificationsDenied : SetupFailure(SetupStep.Prepare)
    /** 006: `pm grant … WRITE_SECURE_SETTINGS` printed an error or the permission isn't there. */
    data object GrantFailed : SetupFailure(SetupStep.Grant)
    /** [systemMessage] has account names redacted. */
    data class Unknown(val systemMessage: String) : SetupFailure(SetupStep.Check)
}

/**
 * Which flow is running: 003 self-provisioning, or 006 "Set up app control" on a device that is
 * already provisioned (Prepare, Pair, Connect, Grant, Done).
 */
enum class SetupMode { OWNER, APP_CONTROL }

/** data-model.md `SetupState`. */
data class SetupState(
    val step: SetupStep = SetupStep.Prepare,
    val failure: SetupFailure? = null,
    val failedFrom: SetupStep? = null,
    val mode: SetupMode = SetupMode.OWNER,
) {
    /** Where "Try again" goes. App-control mode has no Check/Provision; those retry from Grant. */
    val retryStep: SetupStep
        get() {
            val from = failure?.retryFrom ?: SetupStep.Prepare
            return if (mode == SetupMode.APP_CONTROL && from in OWNER_ONLY) SetupStep.Grant else from
        }

    private companion object {
        val OWNER_ONLY = setOf(SetupStep.Check, SetupStep.Provision)
    }
}

sealed interface SetupEvent {
    data object Ready : SetupEvent
    data object Paired : SetupEvent
    data object Connected : SetupEvent
    data object ChecksPassed : SetupEvent
    /** Bastion already is device owner (found during Check). */
    data object AlreadyOwner : SetupEvent
    data object Provisioned : SetupEvent
    /** 006: the grant and the timeout are done (app-control mode). */
    data object Granted : SetupEvent
    data class Fail(val failure: SetupFailure) : SetupEvent
    data object Retry : SetupEvent
    data object Cancel : SetupEvent
}

/** Pure reducer for a setup attempt. Events that don't apply to the current step are ignored. */
object SelfProvisionFlow {
    fun reduce(state: SetupState, event: SetupEvent): SetupState {
        val step = state.step
        if (step.terminal) return state
        val appControl = state.mode == SetupMode.APP_CONTROL
        return when (event) {
            SetupEvent.Ready -> advance(state, SetupStep.Prepare, SetupStep.Pair)
            SetupEvent.Paired -> advance(state, SetupStep.Pair, SetupStep.Connect)
            SetupEvent.Connected ->
                advance(state, SetupStep.Connect, if (appControl) SetupStep.Grant else SetupStep.Check)
            SetupEvent.ChecksPassed -> advance(state, SetupStep.Check, SetupStep.Provision)
            SetupEvent.AlreadyOwner -> advance(state, SetupStep.Check, SetupStep.Done)
            SetupEvent.Provisioned -> advance(state, SetupStep.Provision, SetupStep.Done)
            SetupEvent.Granted -> advance(state, SetupStep.Grant, SetupStep.Done)
            is SetupEvent.Fail ->
                if (step == SetupStep.Failed) state.copy(failure = event.failure)
                else state.copy(step = SetupStep.Failed, failure = event.failure, failedFrom = step)
            SetupEvent.Retry ->
                if (step == SetupStep.Failed) SetupState(state.retryStep, mode = state.mode)
                else state
            SetupEvent.Cancel -> SetupState(SetupStep.Cancelled, mode = state.mode)
        }
    }

    private fun advance(state: SetupState, from: SetupStep, to: SetupStep) =
        if (state.step == from) SetupState(to, mode = state.mode) else state
}
