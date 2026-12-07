package com.bastion.kiosk.appcontrol

import android.os.Build

/**
 * Plain words for app control (006 contracts/admin-ui.md; 008 contracts/admin-home-app-control.md).
 */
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

    fun waiting(kind: RunKind) = "Waiting for Wi-Fi to ${if (kind == RunKind.RESTORE) "restore" else "quiet"} apps."

    /** The status card's progress line (008 contracts/admin-home-app-control.md). */
    fun progressTitle(p: RunProgress): String {
        val work = when (p.kind) {
            RunKind.RESTORE -> "Restoring apps"
            RunKind.QUIET -> "Quieting apps"
            RunKind.SETUP -> "Setting up app control"
        }
        return if (p.position == null) work else "$work · step ${p.position} of ${p.total}"
    }

    fun setupAgain() = "App control needs setup again."

    /** The accent summary of Hardening › Quiet other apps (008 contracts/admin-home-app-control.md). */
    fun quietSummary(s: StoredStatus, phase: RunPhase, on: Boolean): String? = when {
        phase is RunPhase.Running -> "Running…"
        else -> lastRun(s) ?: if (on) "While kiosk runs" else null
    }

    /** The last run's result line, or null when there is none worth showing. */
    fun lastRun(s: StoredStatus): String? = when {
        s.lastKind == null || s.failure != null -> null
        s.lastKind == RunKind.RESTORE -> if (s.owed == 0) "All apps back to normal at ${time(s.lastFinishedAt)}." else null
        else -> "Quieted ${s.owed} apps at ${time(s.lastFinishedAt)}. ${s.closed} closed."
    }

    fun owed(n: Int) = "$n apps still restricted. Bastion will retry when Wi-Fi connects."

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

        /** [step] as a line of its own, starting with a capital. */
        fun stepLine(s: RunStep): String = step(s).replaceFirstChar { it.uppercase() }

        /** These failures show **Set up app control**. */
        fun needsSetup(f: RunFailure) = f == RunFailure.UNAUTHORISED || f == RunFailure.SETUP_NEEDED
    }
}
