package com.bastion.kiosk.exit

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import com.bastion.kiosk.R
import com.bastion.kiosk.ui.SessionPinActivity
import java.util.Date

/**
 * Bastion's kiosk notifications (009 contracts/admin-ui.md "Notifications"): the ongoing exit
 * notification for the shade exit and the kiosk hours start warning. A seam so the controller and
 * the schedule can be tested against a fake.
 */
interface ExitNotifier {
    /** Posts "Kiosk is on"; tapping it opens the session PIN (FR-002, research R4). */
    fun showExit()

    fun hideExit()

    /** Posts "Kiosk starts in 1 minute" for a start at [startAt], epoch millis (FR-016). */
    fun showWarning(startAt: Long)

    fun hideWarning()

    /** Bastion's notifications are allowed and the exit channel isn't off (research R3). */
    fun usable(): Boolean
}

/** [ExitNotifier] backed by NotificationManager. */
class AndroidExitNotifier(context: Context) : ExitNotifier {
    private val context = context.applicationContext
    private val manager = this.context.getSystemService(NotificationManager::class.java)

    override fun showExit() {
        ensureChannels()
        // Immutable and explicit; a user tap starts it, so no background-start opt-in (research R6).
        val pin = PendingIntent.getActivity(
            context,
            REQUEST_EXIT,
            Intent(context, SessionPinActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val exit = Notification.Action.Builder(null, context.getString(R.string.exit_notif_action), pin).build()
        post(
            EXIT_ID,
            Notification.Builder(context, CHANNEL_EXIT)
                .setSmallIcon(R.drawable.ic_stat_setup)
                .setContentTitle(context.getString(R.string.exit_notif_title))
                .setContentText(context.getString(R.string.exit_notif_text))
                .setContentIntent(pin)
                .addAction(exit)
                // A device owner keeps ongoing notifications non-dismissible (research R4, gate G4).
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .build(),
        )
    }

    override fun hideExit() = cancel(EXIT_ID)

    override fun showWarning(startAt: Long) {
        ensureChannels()
        val at = DateFormat.getTimeFormat(context).format(Date(startAt))
        post(
            WARNING_ID,
            Notification.Builder(context, CHANNEL_HOURS)
                .setSmallIcon(R.drawable.ic_stat_setup)
                .setContentTitle(context.getString(R.string.hours_warning_title))
                .setContentText(context.getString(R.string.hours_warning_text, at))
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .build(),
        )
    }

    override fun hideWarning() = cancel(WARNING_ID)

    override fun usable(): Boolean {
        ensureChannels()
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(CHANNEL_EXIT) ?: return false
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Idempotent; Android keeps the user's channel changes. */
    private fun ensureChannels() {
        runCatching {
            manager.createNotificationChannels(
                listOf(
                    NotificationChannel(
                        CHANNEL_EXIT,
                        context.getString(R.string.exit_channel_name),
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = context.getString(R.string.exit_channel_description)
                        setShowBadge(false)
                    },
                    NotificationChannel(
                        CHANNEL_HOURS,
                        context.getString(R.string.hours_channel_name),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply { description = context.getString(R.string.hours_channel_description) },
                ),
            )
        }
    }

    private fun post(id: Int, notification: Notification) {
        if (!manager.areNotificationsEnabled()) return
        runCatching { manager.notify(id, notification) }
    }

    private fun cancel(id: Int) {
        runCatching { manager.cancel(id) }
    }

    companion object {
        const val CHANNEL_EXIT = "kiosk_exit"
        const val CHANNEL_HOURS = "kiosk_hours"
        private const val EXIT_ID = 9001
        private const val WARNING_ID = 9002
        private const val REQUEST_EXIT = 9001
    }
}
