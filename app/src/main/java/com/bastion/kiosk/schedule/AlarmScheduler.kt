package com.bastion.kiosk.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** The kiosk hours alarms; one of each kind is set at a time (research R5, R7). */
enum class AlarmKind {
    /** The next scheduled start or stop. */
    CHANGE,

    /** One minute before a scheduled start (FR-016). */
    WARNING,

    /** A scheduled switch found another switch running; try again in 30 s (FR-014). */
    RETRY;

    val action: String get() = "com.bastion.kiosk.schedule.$name"

    companion object {
        fun fromAction(action: String?): AlarmKind? = entries.firstOrNull { it.action == action }
    }
}

/** A seam over AlarmManager so the schedule is tested on the JVM. */
interface AlarmScheduler {
    /** Sets the [kind] alarm for [atMillis], epoch time, replacing any earlier one. */
    fun set(kind: AlarmKind, atMillis: Long)

    fun cancel(kind: AlarmKind)

    /** False only on API 31–32 when Alarms & reminders is off; alarms may then be late. */
    fun exact(): Boolean
}

/** [AlarmScheduler] on AlarmManager, delivering to [ScheduleReceiver]. */
class AndroidAlarmScheduler(context: Context) : AlarmScheduler {
    private val context = context.applicationContext
    private val manager = this.context.getSystemService(AlarmManager::class.java)

    override fun set(kind: AlarmKind, atMillis: Long) {
        val pending = pending(kind)
        if (exact()) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
                return
            } catch (_: SecurityException) {
                // Exact alarms withdrawn under us: fall through to a window.
            }
        }
        manager.setWindow(AlarmManager.RTC_WAKEUP, atMillis, INEXACT_WINDOW, pending)
    }

    override fun cancel(kind: AlarmKind) = manager.cancel(pending(kind))

    override fun exact(): Boolean =
        // USE_EXACT_ALARM covers API 33+; below 31 exact alarms need no permission.
        if (Build.VERSION.SDK_INT in 31..32) manager.canScheduleExactAlarms() else true

    /** Immutable and explicit; one per kind, so setting a kind again replaces it. */
    private fun pending(kind: AlarmKind): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_BASE + kind.ordinal,
        Intent(context, ScheduleReceiver::class.java).setAction(kind.action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val REQUEST_BASE = 9100
        const val INEXACT_WINDOW = 10 * 60_000L
    }
}
