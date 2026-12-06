package com.bastion.kiosk.provision

/** Steps of one setup attempt (data-model.md `SetupStep`). */
enum class SetupStep { Prepare, Pair, Connect, Check, Provision, Done, Failed, Cancelled;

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
    /** [systemMessage] has account names redacted. */
    data class Unknown(val systemMessage: String) : SetupFailure(SetupStep.Check)
}

/** data-model.md `SetupState`. */
data class SetupState(
    val step: SetupStep = SetupStep.Prepare,
    val failure: SetupFailure? = null,
    val failedFrom: SetupStep? = null,
)

sealed interface SetupEvent {
    data object Ready : SetupEvent
    data object Paired : SetupEvent
    data object Connected : SetupEvent
    data object ChecksPassed : SetupEvent
    /** Bastion already is device owner (found during Check). */
    data object AlreadyOwner : SetupEvent
    data object Provisioned : SetupEvent
    data class Fail(val failure: SetupFailure) : SetupEvent
    data object Retry : SetupEvent
    data object Cancel : SetupEvent
}

/** Pure reducer for a setup attempt. Events that don't apply to the current step are ignored. */
object SelfProvisionFlow {
    fun reduce(state: SetupState, event: SetupEvent): SetupState {
        val step = state.step
        if (step.terminal) return state
        return when (event) {
            SetupEvent.Ready -> advance(state, SetupStep.Prepare, SetupStep.Pair)
            SetupEvent.Paired -> advance(state, SetupStep.Pair, SetupStep.Connect)
            SetupEvent.Connected -> advance(state, SetupStep.Connect, SetupStep.Check)
            SetupEvent.ChecksPassed -> advance(state, SetupStep.Check, SetupStep.Provision)
            SetupEvent.AlreadyOwner -> advance(state, SetupStep.Check, SetupStep.Done)
            SetupEvent.Provisioned -> advance(state, SetupStep.Provision, SetupStep.Done)
            is SetupEvent.Fail ->
                if (step == SetupStep.Failed) state.copy(failure = event.failure)
                else SetupState(SetupStep.Failed, event.failure, step)
            SetupEvent.Retry ->
                if (step == SetupStep.Failed) SetupState(state.failure?.retryFrom ?: SetupStep.Prepare)
                else state
            SetupEvent.Cancel -> SetupState(SetupStep.Cancelled)
        }
    }

    private fun advance(state: SetupState, from: SetupStep, to: SetupStep) =
        if (state.step == from) SetupState(to) else state
}
