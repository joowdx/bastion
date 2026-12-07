package com.bastion.kiosk.provision

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BlockingIoTest {
    /** Parks like libadb's AdbStream.read when no data and no close ever arrive. */
    private fun parkedRead(): String {
        val lock = Object()
        try {
            synchronized(lock) { while (true) lock.wait() }
        } catch (e: InterruptedException) {
            // libadb wraps the interrupt in an IOException.
            throw IOException().apply { initCause(e) }
        }
    }

    @Test fun timeoutEndsAParkedRead() = runBlocking {
        val started = System.nanoTime()
        val thrown = runCatching {
            withTimeout(300) { interruptibleIo(Dispatchers.IO, wrap = ::ConnectionLost) { parkedRead() } }
        }.exceptionOrNull()
        val ms = (System.nanoTime() - started) / 1_000_000
        // The caller sees its own timeout, not libadb's wrapped interrupt.
        assertTrue("got $thrown", thrown is TimeoutCancellationException)
        assertTrue("took $ms ms", ms < 5_000)
    }

    @Test fun otherFailuresAreWrapped() = runBlocking {
        val thrown = runCatching {
            interruptibleIo(Dispatchers.IO, wrap = ::ConnectionLost) { throw IOException("reset") }
        }.exceptionOrNull()
        assertTrue("got $thrown", thrown is ConnectionLost)
    }

    @Test fun returnsTheResult() = runBlocking {
        assertEquals("ok", interruptibleIo(Dispatchers.IO, wrap = ::ConnectionLost) { "ok" })
    }
}
