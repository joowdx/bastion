package com.bastion.kiosk.provision

import com.bastion.kiosk.appcontrol.AppBatch
import com.bastion.kiosk.appcontrol.AppCommand
import com.bastion.kiosk.appcontrol.PackageName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellOutputTest {
    /**
     * Serves [chunks] in order, then behaves like libadb 3.1.1 after a pending close: the next
     * read would wait forever. Here it fails the test instead.
     */
    private class Stream(vararg chunks: String) {
        private val queue = ArrayDeque(chunks.map { it.toByteArray() })
        var reads = 0
        fun read(buf: ByteArray): Int {
            reads++
            val next = queue.removeFirstOrNull() ?: throw AssertionError("read after the last output would hang")
            next.copyInto(buf)
            return next.size
        }
    }

    @Test fun commandEndsWithTheFixedMarker() {
        assertEquals("ps -A -o NAME; echo @@END", ShellOutput.command("ps -A -o NAME"))
    }

    @Test fun stopsAtTheMarkerWithoutReadingAgain() {
        val s = Stream("system_server\n", "com.example.app\n@@END\n")
        assertEquals("system_server\ncom.example.app\n", ShellOutput.readUntilEnd(s::read))
        assertEquals(2, s.reads)
    }

    @Test fun markerSplitAcrossReads() {
        val s = Stream("out\n@@E", "ND\n")
        assertEquals("out\n", ShellOutput.readUntilEnd(s::read))
    }

    @Test fun markerAloneMeansNoOutput() {
        assertEquals("", ShellOutput.readUntilEnd(Stream("@@END\n")::read))
    }

    @Test fun crlfMarkerCounts() {
        assertEquals("out\r\n", ShellOutput.readUntilEnd(Stream("out\r\n@@END\r\n")::read))
    }

    @Test fun markerInsideALineDoesNotEnd() {
        val s = Stream("x@@END\n", "@@END\n")
        assertEquals("x@@END\n", ShellOutput.readUntilEnd(s::read))
        assertEquals(2, s.reads)
    }

    @Test fun closeBeforeMarkerReturnsWhatArrived() {
        var served = false
        val out = ShellOutput.readUntilEnd { buf ->
            if (served) -1 else { served = true; "partial\n".toByteArray().copyInto(buf); 8 }
        }
        assertEquals("partial\n", out)
    }

    /** The v0.8.0 stall: the appops batch's last marker and the close arrived together. */
    @Test fun batchOutputSplitsAfterTheEndMarker() {
        val batch = AppBatch(
            listOf("com.example.a", "com.example.b").map { AppCommand.GetBackgroundMode(PackageName(it)) },
        )
        val s = Stream("No operations.\nDefault mode: allow\n@@B1\n", "RUN_ANY_IN_BACKGROUND: ignore\n@@B2\n@@END\n")
        val results = batch.split(ShellOutput.readUntilEnd(s::read))
        assertEquals(2, results.size)
        assertTrue(results.all { it.isSuccess })
        assertEquals("RUN_ANY_IN_BACKGROUND: ignore", results[1].getOrThrow())
    }
}
