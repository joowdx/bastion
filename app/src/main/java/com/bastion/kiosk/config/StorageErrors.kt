package com.bastion.kiosk.config

import android.util.Log
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

/**
 * Runs [block], or logs and returns [fallback] when Bastion's data can't be read or written, as on
 * full storage. For steps that something more important must not wait on, like lifting policies.
 * Only [IOException]: cancellation and bugs still pass through.
 */
internal suspend fun <T> orOnIoError(fallback: T, tag: String, step: String, block: suspend () -> T): T =
    try {
        block()
    } catch (e: IOException) {
        Log.w(tag, "$step failed", e)
        fallback
    }

/** Collects again after a storage error, so one failed read doesn't end a collector for good. */
internal fun <T> Flow<T>.untilReadable(tag: String): Flow<T> = retryWhen { e, _ ->
    (e is IOException).also {
        if (it) {
            Log.w(tag, "storage", e)
            delay(5.seconds)
        }
    }
}
