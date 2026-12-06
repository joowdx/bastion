package com.bastion.kiosk.provision

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * FR-006 / constitution III: no app code opens a network connection itself. The only network
 * use is libadb's loopback socket, reached through LibAdbShell with a fixed 127.0.0.1 host.
 */
class LoopbackOnlyTest {

    private val forbidden = listOf(
        Regex("""\bSocket\s*\("""),
        Regex("""\bSSLSocket"""),
        Regex("""\bDatagramSocket\b"""),
        Regex("""\bURL\s*\("""),
        Regex("""\bopenConnection\s*\("""),
        Regex("""\bHttpURLConnection\b"""),
        Regex("""\bHttpsURLConnection\b"""),
        Regex("""\bokhttp3\b"""),
    )

    @Test
    fun noNetworkCodeOutsideLibAdbShell() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") && it.name != "LibAdbShell.kt" }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    if (forbidden.any { it.containsMatchIn(line) }) "${file.path}:${i + 1}: ${line.trim()}" else null
                }
            }
            .toList()
        assertEquals("Network code outside LibAdbShell:\n" + offenders.joinToString("\n"), emptyList<String>(), offenders)
    }

    @Test
    fun libAdbShellOnlyTargetsLoopback() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val source = root.walkTopDown().first { it.name == "LibAdbShell.kt" }.readText()
        val hosts = Regex(""""(\d{1,3}(?:\.\d{1,3}){3})"""").findAll(source).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("127.0.0.1"), hosts)
    }
}
