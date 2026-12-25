package com.bastion.kiosk.ui.apps

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which apps the grid and the picker list, and in what order. */
class AppListsTest {
    private val self = "com.bastion.kiosk"
    private fun app(name: String) = AppEntry(name, name.uppercase(), ActivityInfo())
    private val a = app("a")
    private val b = app("b")

    @Test fun `the grid keeps the allowed order, skips missing apps and repeats`() {
        assertEquals(listOf(b, a), inOrder(listOf("b", "gone", "a", "b"), listOf(a, app("c"), b)) { it.packageName })
    }

    @Test fun `last loaded apps show only when some are still allowed`() {
        assertEquals(listOf(a), startWith(listOf("a", "new"), listOf(a, b)) { it.packageName })
        assertNull(startWith(listOf("new"), listOf(a, b)) { it.packageName })
        assertNull(startWith(listOf("a"), emptyList<AppEntry>()) { it.packageName })
    }

    @Test fun `the picker lists missing allowed apps first`() {
        val rows = pickerRows(listOf(a, b), selected = listOf("b", "gone.2", "gone.1", "gone.2"), self = self)
        assertEquals(listOf("gone.2", "gone.1", "a", "b"), rows.map { it.packageName })
        assertEquals(listOf(false, false, true, true), rows.map { it.installed })
    }

    @Test fun `the picker never lists Bastion or a blank package as missing`() {
        assertEquals(listOf(a), pickerRows(listOf(a), selected = listOf(self, "", " ", "a"), self = self))
    }
}
