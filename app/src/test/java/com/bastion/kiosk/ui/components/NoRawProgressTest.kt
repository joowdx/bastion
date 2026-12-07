package com.bastion.kiosk.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * 008 FR-009, FR-010: progress is drawn only through ui/components/Busy.kt, which follows the
 * system's remove-animations setting. A raw Material indicator elsewhere would freeze when
 * animations are off.
 */
class NoRawProgressTest {
    private val raw = Regex("""\b(Circular|Linear)ProgressIndicator\s*\(""")
    private val root get() = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test
    fun progressIndicatorsOnlyInBusy() {
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.invariantSeparatorsPath.endsWith("ui/components/Busy.kt").not() }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    if (raw.containsMatchIn(line)) "${file.path}:${i + 1}: ${line.trim()}" else null
                }
            }
            .toList()
        assertEquals("Raw progress indicators outside Busy.kt:\n" + offenders.joinToString("\n"), emptyList<String>(), offenders)
    }
}
