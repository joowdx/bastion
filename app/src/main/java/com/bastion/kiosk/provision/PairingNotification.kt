package com.bastion.kiosk.provision

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bastion.kiosk.R
import com.bastion.kiosk.ui.setup.SelfProvisionActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The "Enter pairing code" notification (research R5, contracts/setup-flow-ui.md). The code is
 * typed into its reply so the system pairing dialog stays open.
 */
object PairingNotification {
    private const val CHANNEL_ID = "setup"
    private const val NOTIFICATION_ID = 3003
    const val KEY_CODE = "pairing_code"

    /** True when Bastion may post notifications (permission granted and not blocked). */
    fun enabled(context: Context): Boolean = manager(context).areNotificationsEnabled()

    /** Asks for the code; [error] (a failure title) is shown above "Reply to try again". */
    fun showPrompt(context: Context, error: String? = null) {
        val reply = RemoteInput.Builder(KEY_CODE)
            .setLabel(context.getString(R.string.setup_notif_reply_label))
            .build()
        // RemoteInput needs a mutable PendingIntent; it is explicit, to a non-exported receiver.
        val replyIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, PairingCodeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val action = Notification.Action.Builder(
            null,
            context.getString(R.string.setup_notif_reply_action),
            replyIntent,
        ).addRemoteInput(reply).build()
        val title = error ?: context.getString(R.string.setup_notif_prompt_title)
        val text = if (error != null) context.getString(R.string.setup_notif_retry)
        else context.getString(R.string.setup_notif_prompt_text)
        post(context, builder(context).setContentTitle(title).setContentText(text).addAction(action).build())
    }

    fun showWorking(context: Context) = post(
        context,
        builder(context).setContentTitle(context.getString(R.string.setup_notif_working))
            .setProgress(0, 0, true)
            .build(),
    )

    fun showPaired(context: Context) = post(
        context,
        builder(context).setContentTitle(context.getString(R.string.setup_notif_paired_title))
            .setContentText(context.getString(R.string.setup_notif_paired_text))
            .setAutoCancel(true)
            .build(),
    )

    fun cancel(context: Context) = manager(context).cancel(NOTIFICATION_ID)

    private fun builder(context: Context): Notification.Builder {
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, SelfProvisionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_setup)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS)
    }

    private fun post(context: Context, notification: Notification) {
        if (!enabled(context)) return
        runCatching { manager(context).notify(NOTIFICATION_ID, notification) }
    }

    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.setup_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.setup_channel_description) }
        manager(context).createNotificationChannel(channel)
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
}

/**
 * Receives the notification reply, finds the pairing port and pairs within the broadcast's
 * time budget (`goAsync`, research R5). Non-exported.
 */
class PairingCodeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(PairingNotification.KEY_CODE)
            ?.toString() ?: return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(BUDGET_MS) { handle(app, code) }
                    ?: PairingNotification.showPrompt(app, app.getString(R.string.setup_fail_pairing_title))
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, code: String) {
        // Opens a session if the process died after "I'm ready" (T018).
        val session = SelfProvisionSession.open(context)
        if (SelfProvisioner.normalizeCode(code) == null) {
            PairingNotification.showPrompt(context, context.getString(R.string.setup_code_invalid))
            return
        }
        PairingNotification.showWorking(context)
        val port = session.ports.pairingPort()
        when (val result = session.provisioner.submitCode(port, code)) {
            CodeResult.Paired -> PairingNotification.showPaired(context)
            CodeResult.Invalid ->
                PairingNotification.showPrompt(context, context.getString(R.string.setup_code_invalid))
            is CodeResult.Failed -> PairingNotification.showPrompt(context, result.failure.text(context).title)
            CodeResult.Ignored ->
                if (session.state.value.step in PAST_PAIRING) PairingNotification.showPaired(context)
                else PairingNotification.cancel(context)
        }
    }

    private companion object {
        const val BUDGET_MS = 9_000L
        val PAST_PAIRING = setOf(SetupStep.Connect, SetupStep.Check, SetupStep.Provision, SetupStep.Grant, SetupStep.Done)
    }
}
