package com.bastion.kiosk.appcontrol

/**
 * Where a run is among its kind's fixed steps (008 data-model.md RunProgress, research R3). A step
 * the runner skips is passed over, so [position] only moves forward within a run.
 */
data class RunProgress(val kind: RunKind, val step: RunStep, val position: Int?, val total: Int) {
    val fraction: Float? get() = position?.let { it.toFloat() / total }

    companion object {
        private val QUIET = listOf(
            RunStep.TURNING_ON_DEBUGGING, RunStep.CONNECTING, RunStep.READING_APPS, RunStep.CLOSING,
            RunStep.RESTRICTING, RunStep.RELEASING, RunStep.TURNING_OFF_DEBUGGING,
        )
        private val RESTORE = listOf(
            RunStep.TURNING_ON_DEBUGGING, RunStep.CONNECTING, RunStep.RELEASING, RunStep.TURNING_OFF_DEBUGGING,
        )

        /** SETUP runs have no fixed list, so they never show a position. */
        private fun steps(kind: RunKind) = when (kind) {
            RunKind.QUIET -> QUIET
            RunKind.RESTORE -> RESTORE
            RunKind.SETUP -> emptyList()
        }

        fun of(kind: RunKind, step: RunStep): RunProgress {
            val list = steps(kind)
            val i = list.indexOf(step)
            return RunProgress(kind, step, if (i < 0) null else i + 1, list.size)
        }
    }
}
