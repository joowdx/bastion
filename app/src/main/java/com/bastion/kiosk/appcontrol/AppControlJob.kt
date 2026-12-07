package com.bastion.kiosk.appcontrol

import android.app.job.JobParameters
import android.app.job.JobService
import com.bastion.kiosk.BastionApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs app control off the kiosk's path (research R7): a quiet, restore or retry run when Wi-Fi
 * is connected, or the 60 s watchdog that turns Wireless debugging off (research R9). Scheduled
 * only by [AppControl]; persisted, so it survives reboots.
 */
class AppControlJob : JobService() {
    private val running = ConcurrentHashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val app = BastionApp.from(this)
        val control = app.appControl
        val kind = params.extras.getString(EXTRA_KIND) ?: KIND_RUN
        running[params.jobId] = app.scope.launch {
            var retry = false
            try {
                if (kind == KIND_OFF) control.debuggingOffIfOwed() else retry = control.runNow()
            } finally {
                // After onStopJob the job is already gone; only a run that ended on its own reports.
                if (running.remove(params.jobId) != null) jobFinished(params, retry)
            }
        }
        return true
    }

    /** Android stopped the job (Wi-Fi lost, or rescheduled): cancel and ask to run again. */
    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return params.extras.getString(EXTRA_KIND) != KIND_OFF
    }

    companion object {
        const val EXTRA_KIND = "kind"
        const val KIND_RUN = "run"
        const val KIND_OFF = "off"
    }
}
