package com.bastion.kiosk.provision

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * FR-006 / constitution III: no app code opens a network connection itself. The network use is
 * libadb's loopback socket, reached through LibAdbShell with a fixed 127.0.0.1 host, and the
 * release check in UpdateClient (004 research R5), reached only through UpdateManager.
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

    private val root get() = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private val networkFiles = setOf("LibAdbShell.kt", "UpdateClient.kt")

    @Test
    fun noNetworkCodeOutsideAllowedFiles() {
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") && it.name !in networkFiles }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    if (forbidden.any { it.containsMatchIn(line) }) "${file.path}:${i + 1}: ${line.trim()}" else null
                }
            }
            .toList()
        assertEquals("Network code outside $networkFiles:\n" + offenders.joinToString("\n"), emptyList<String>(), offenders)
    }

    @Test
    fun libAdbShellOnlyTargetsLoopback() {
        val source = root.walkTopDown().first { it.name == "LibAdbShell.kt" }.readText()
        val hosts = Regex(""""(\d{1,3}(?:\.\d{1,3}){3})"""").findAll(source).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("127.0.0.1"), hosts)
    }

    @Test
    fun updateClientOnlyNamesGitHubApi() {
        val source = root.walkTopDown().first { it.name == "UpdateClient.kt" }.readText()
        val hosts = Regex("""https?://([A-Za-z0-9.-]+)""").findAll(source).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("api.github.com"), hosts)
        assertEquals("no cleartext URLs", false, source.contains("http://"))
    }

    @Test
    fun onlyUpdateManagerUsesUpdateClient() {
        val users = root.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") }
            .filter { it.name != "UpdateClient.kt" && it.name != "UpdateManager.kt" }
            .filter { Regex("""UpdateClient\b""").containsMatchIn(it.readText()) }
            .map { it.path }
            .toList()
        assertEquals(emptyList<String>(), users)
    }
}
