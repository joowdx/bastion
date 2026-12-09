package com.bastion.kiosk.policy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat

/**
 * "Lock volume": holds each volume where it was when kiosk started and puts it back whenever it
 * changes. Replaces `DISALLOW_ADJUST_VOLUME`, which also mutes the master volume, so kiosk went
 * silent. Lives with Bastion's process, so it is called from the main thread only.
 */
class VolumeLock(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private var held: Map<Int, Int>? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = restore()
    }

    fun hold(on: Boolean) {
        if (on == (held != null)) return
        if (on) {
            held = STREAMS.associateWith { audio.getStreamVolume(it) }
            ContextCompat.registerReceiver(app, receiver, IntentFilter(VOLUME_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        } else {
            held = null
            runCatching { app.unregisterReceiver(receiver) }
        }
    }

    private fun restore() {
        held?.forEach { (stream, level) ->
            if (audio.getStreamVolume(stream) != level) {
                // Ring and notification can't change under Do Not Disturb; leave them then.
                runCatching { audio.setStreamVolume(stream, level, 0) }
            }
        }
    }

    private companion object {
        /** Sent by the system on every stream volume change; not in the public SDK. */
        const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        val STREAMS = listOf(
            AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_RING,
            AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_ALARM,
            AudioManager.STREAM_SYSTEM,
        )
    }
}
