package com.bastion.kiosk.appcontrol

import android.os.Build

/** Plain words for the app control status (contracts/admin-ui.md "App control status"). */
class AppControlText(
    /** Adds the Auto Blocker hint (research R1, T041). */
    private val samsung: Boolean = Build.MANUFACTURER.equals("samsung", ignoreCase = true),
    private val time: (Long) -> String,
) {
    fun failure(f: RunFailure): String = when (f) {
        RunFailure.NO_WIFI -> "Needs Wi-Fi. Will retry when Wi-Fi connects."
        RunFailure.NETWORK_NOT_TRUSTED ->
            "This Wi-Fi network isn't allowed for wireless debugging. Open Developer options › Wireless " +
                "debugging on this network and allow it (tick Always allow)."
        RunFailure.UNAUTHORISED, RunFailure.SETUP_NEEDED -> "Setup needs to be done again."
        RunFailure.DEBUGGING_DID_NOT_START ->
            "Wireless debugging wouldn't turn on." + if (samsung) " Check that Auto Blocker is off." else ""
        RunFailure.TIMEOUT, RunFailure.CONNECTION_LOST -> "The run was interrupted. Will retry when Wi-Fi next connects."
    }

    fun phase(p: RunPhase): String? = when (p) {
        RunPhase.Idle -> null
        is RunPhase.Waiting -> "Waiting for Wi-Fi to ${if (p.kind == RunKind.RESTORE) "restore" else "quiet"} apps."
        is RunPhase.Running -> "${if (p.kind == RunKind.RESTORE) "Restoring" else "Quieting"} apps…: ${step(p.step)}"
    }

    /** The last run's result line, or null when there is none worth showing. */
    fun lastRun(s: StoredStatus): String? = when {
        s.lastKind == null || s.failure != null -> null
        s.lastKind == RunKind.RESTORE -> if (s.owed == 0) "All apps back to normal at ${time(s.lastFinishedAt)}." else null
        else -> "Quieted ${s.owed} apps at ${time(s.lastFinishedAt)}. ${s.closed} closed."
    }

    fun owed(n: Int) = "$n apps still restricted. Bastion will retry when Wi-Fi connects."

    fun failedApps(labels: List<String>) = "Couldn't handle: ${labels.joinToString(", ")}"

    companion object {
        fun step(s: RunStep): String = when (s) {
            RunStep.TURNING_ON_DEBUGGING -> "turning on wireless debugging"
            RunStep.CONNECTING -> "connecting"
            RunStep.PAIRING -> "pairing"
            RunStep.CHECKING_ACCESS -> "checking access"
            RunStep.READING_APPS -> "reading apps"
            RunStep.CLOSING -> "closing apps"
            RunStep.RESTRICTING -> "restricting apps"
            RunStep.RELEASING -> "releasing apps"
            RunStep.TURNING_OFF_DEBUGGING -> "turning off wireless debugging"
        }

        /** These failures show **Set up app control**. */
        fun needsSetup(f: RunFailure) = f == RunFailure.UNAUTHORISED || f == RunFailure.SETUP_NEEDED
    }
}
