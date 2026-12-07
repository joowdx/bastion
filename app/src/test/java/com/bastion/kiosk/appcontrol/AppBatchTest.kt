package com.bastion.kiosk.appcontrol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** contracts/adb-commands.md "Batches", research R6. */
class AppBatchTest {
    private fun p(n: String) = PackageName(n)
    private val three = AppBatch(
        listOf(
            AppCommand.GetBackgroundMode(p("com.example.a")),
            AppCommand.GetBackgroundMode(p("com.example.b")),
            AppCommand.ForceStop(p("com.example.c")),
        ),
    )

    @Test fun `renders commands joined by numbered markers`() {
        assertEquals(
            "cmd appops get com.example.a RUN_ANY_IN_BACKGROUND; echo @@B1; " +
                "cmd appops get com.example.b RUN_ANY_IN_BACKGROUND; echo @@B2; " +
                "am force-stop com.example.c; echo @@B3",
            three.render(),
        )
    }

    @Test fun `splits output into one result per command`() {
        val out = three.split(AppFixtures.read("batch_ok.txt"))
        assertEquals(3, out.size)
        assertEquals("RUN_ANY_IN_BACKGROUND: allow; time=+2d ago", out[0].getOrThrow())
        assertEquals("No operations.\nDefault mode: allow", out[1].getOrThrow())
        assertEquals("", out[2].getOrThrow())
    }

    @Test fun `a missing marker fails that command and every later one`() {
        val out = three.split(AppFixtures.read("batch_missing_marker.txt"))
        assertEquals(3, out.size)
        assertTrue(out[0].isSuccess)
        assertTrue(out[1].exceptionOrNull() is MissingMarker)
        assertTrue(out[2].exceptionOrNull() is MissingMarker)
    }

    @Test fun `markers out of order or quoted in output do not split`() {
        val out = three.split("x @@B1\n@@B2\n@@B1\n@@B3\n")
        assertTrue(out[0].isSuccess)
        assertEquals("x @@B1\n@@B2", out[0].getOrThrow())
        assertTrue(out[1].isFailure)
        assertTrue(out[2].isFailure)
    }

    @Test fun `windows line endings split too`() {
        val out = three.split("a\r\n@@B1\r\n@@B2\r\n@@B3\r\n")
        assertEquals(listOf("a", "", ""), out.map { it.getOrThrow() })
    }

    @Test fun `25 commands are allowed, 26 and 0 are rejected`() {
        val cmd = AppCommand.ForceStop(p("com.example.a"))
        assertEquals(25, AppBatch(List(AppBatch.MAX) { cmd }).commands.size)
        assertThrows(IllegalArgumentException::class.java) { AppBatch(List(26) { cmd }) }
        assertThrows(IllegalArgumentException::class.java) { AppBatch(emptyList()) }
    }

    @Test fun `chunked splits long lists into batches of at most 25`() {
        val cmds = List(60) { AppCommand.ForceStop(p("com.example.a$it")) }
        assertEquals(listOf(25, 25, 10), AppBatch.chunked(cmds).map { it.commands.size })
        assertEquals(emptyList<AppBatch>(), AppBatch.chunked(emptyList()))
    }
}
