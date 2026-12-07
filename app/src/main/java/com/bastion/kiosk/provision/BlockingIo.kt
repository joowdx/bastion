package com.bastion.kiosk.provision

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

/**
 * Runs a blocking libadb call so that cancellation and timeouts actually stop it.
 *
 * libadb's stream reads park in `Object.wait()` until data or a close arrives, and a dropped
 * connection never closes its streams, so a plain `withContext(IO)` call can block forever: the
 * app-control run's 45 s timeout fired but the run never ended (006, v0.8.0 "reading apps"). The
 * thread is interrupted on cancellation instead, and the caller sees its own cancellation (e.g.
 * the timeout) rather than libadb's wrapped InterruptedException. Any other failure is mapped
 * through [wrap].
 */
internal suspend fun <T> interruptibleIo(
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    wrap: (Exception) -> Exception,
    block: () -> T,
): T = try {
    runInterruptible(dispatcher, block)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    currentCoroutineContext().ensureActive()
    throw wrap(e)
}
