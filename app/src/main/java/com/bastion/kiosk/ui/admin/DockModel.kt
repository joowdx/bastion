package com.bastion.kiosk.ui.admin

import com.bastion.kiosk.appcontrol.AppControlText
import com.bastion.kiosk.appcontrol.RunPhase
import com.bastion.kiosk.appcontrol.RunProgress
import com.bastion.kiosk.policy.KioskSwitch

/** The dock's main button: Start (accent) or Stop (error colour). */
enum class DockMain { START, STOP }

/** What fills the main button behind its label (011 research R3). */
sealed interface DockFill {
    data object None : DockFill
    /** Work of unknown length: a moving band. */
    data object Sweep : DockFill
    /** A run with a fixed step list: filled to [fraction] of the width. */
    data class Steps(val fraction: Float) : DockFill
}

/**
 * What the admin home's kiosk dock shows (011 data-model.md DockModel): the state lines and the
 * button row, decided from the kiosk state, the start/stop switch and the app-control run.
 */
data class DockModel(
    val backShown: Boolean,
    val main: DockMain,
    val label: String,
    val mainEnabled: Boolean,
    val mainDisabledLook: Boolean,
    val fill: DockFill,
    val state: String,
    val runLine: String?,
    val progressDescription: String?,
) {
    /** "Back to kiosk" takes taps only while it is fully part of the row. */
    val backEnabled: Boolean get() = backShown

    data class Input(
        val active: Boolean,
        val switching: KioskSwitch,
        val hasProblems: Boolean,
        val phase: RunPhase,
        /** The Kiosk category summary, e.g. "Single app · Home Assistant". */
        val summary: String,
        val text: AppControlText,
    )

    companion object {
        fun of(input: Input): DockModel {
            // 007 contracts/admin-ui.md: stop writes inactive first and start writes active early,
            // so the switch decides what the dock shows while one is in progress.
            val shownActive = when (input.switching) {
                KioskSwitch.STOPPING -> true
                KioskSwitch.STARTING -> false
                KioskSwitch.IDLE -> input.active
            }
            val state = (if (shownActive) "Kiosk running" else "Kiosk off") + " · " + input.summary
            val progress = (input.phase as? RunPhase.Running)?.let { RunProgress.of(it.kind, it.step) }
            val runLine = when (val phase = input.phase) {
                is RunPhase.Running -> input.text.progressTitle(progress!!)
                is RunPhase.Waiting -> input.text.waiting(phase.kind)
                RunPhase.Idle -> null
            }
            val base = DockModel(
                backShown = false,
                main = DockMain.START,
                label = START,
                mainEnabled = !input.hasProblems,
                mainDisabledLook = input.hasProblems,
                fill = DockFill.None,
                state = state,
                runLine = runLine,
                progressDescription = null,
            )
            return when {
                input.switching == KioskSwitch.STARTING -> base.copy(
                    label = STARTING, mainEnabled = false, mainDisabledLook = false,
                    fill = DockFill.Sweep, progressDescription = "Starting kiosk",
                )
                input.switching == KioskSwitch.STOPPING -> base.copy(
                    main = DockMain.STOP, label = STOPPING, mainEnabled = false, mainDisabledLook = false,
                    fill = DockFill.Sweep, progressDescription = "Stopping kiosk",
                )
                // A run while kiosk runs shows in the state lines only; Stop never waits (FR-012).
                input.active -> base.copy(
                    backShown = true, main = DockMain.STOP, label = STOP,
                    mainEnabled = true, mainDisabledLook = false,
                )
                // Start stays available during a run and never waits for it (FR-011). The run shows
                // only in the line above; a fill behind "Start kiosk" read as a frozen animation.
                else -> base
            }
        }

        const val BACK = "Back to kiosk"
        private const val START = "Start kiosk"
        private const val STARTING = "Starting…"
        private const val STOP = "Stop kiosk"
        private const val STOPPING = "Stopping…"

        /** Every label the two buttons can show, for [dockStacked]. */
        val LABELS = listOf(BACK, START, STARTING, STOP, STOPPING)
    }
}

/**
 * Whether the dock's buttons stack, because a label wouldn't fit on one line in its half of
 * [rowWidth] (005 FR-036). [labelWidths] covers every label the dock can show, not just the current
 * ones, so a start or stop never changes the arrangement partway. All in the same unit.
 */
fun dockStacked(labelWidths: List<Int>, rowWidth: Int, gap: Int, buttonPadding: Int): Boolean {
    val room = (rowWidth - gap) / 2 - 2 * buttonPadding
    return labelWidths.any { it > room }
}
