package com.bastion.kiosk.schedule

/** Keeps the alarm set for each kind, as AlarmManager would with one PendingIntent per kind. */
class FakeAlarmScheduler(var exact: Boolean = true) : AlarmScheduler {
    val alarms = mutableMapOf<AlarmKind, Long>()

    override fun set(kind: AlarmKind, atMillis: Long) { alarms[kind] = atMillis }
    override fun cancel(kind: AlarmKind) { alarms.remove(kind) }
    override fun exact() = exact
}
