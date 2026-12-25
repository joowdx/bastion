package com.bastion.kiosk.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** 001 FR-008: the corner taps are the physical top-left corner, in right-to-left layouts too. */
class CornerTapsTest {
    private val root get() = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test fun `every corner tap target is aligned to the physical top left`() {
        val uses = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file -> file.readLines().map { it.trim() } }
            .filter { it.startsWith("CornerTaps(") }
            .toList()
        assertEquals(3, uses.size) // starting screen, grid, fallback
        assertEquals(emptyList<String>(), uses.filterNot { "AbsoluteAlignment.TopLeft" in it })
    }
}
