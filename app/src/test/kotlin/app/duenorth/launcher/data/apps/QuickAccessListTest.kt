package app.duenorth.launcher.data.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickAccessListTest {

    @Test
    fun `removing the last one keeps the list yours, not the defaults`() {
        assertEquals(listOf(QuickAccessList.NONE), QuickAccessList.remove(listOf("a"), "a"))
    }

    @Test
    fun `adding after removing everything drops the marker`() {
        assertEquals(listOf("b"), QuickAccessList.add(listOf(QuickAccessList.NONE), "b", 6))
    }

    @Test
    fun `adding stops at the limit`() {
        val full = listOf("a", "b", "c")
        assertEquals(full, QuickAccessList.add(full, "d", 3))
    }

    // The bug: with 6 saved (from before settings took the last bubble),
    // removing one showed the hidden 6th instead. Edits start from what you see.
    @Test
    fun `removing a bubble never brings a hidden app in`() {
        val saved = listOf("a", "b", "c", "d", "e", "f") // only a–e show (limit 5)
        val start = QuickAccessList.editable(saved, defaults = emptyList(), installed = saved.toSet(), max = 5)
        assertEquals(listOf("a", "c", "d", "e"), QuickAccessList.remove(start, "b"))
    }

    @Test
    fun `apps that are gone don't count`() {
        val saved = listOf("a", "gone", "b")
        assertEquals(listOf("a", "b"), QuickAccessList.editable(saved, emptyList(), installed = setOf("a", "b"), max = 5))
    }

    @Test
    fun `on defaults, the defaults become yours`() {
        assertEquals(listOf("cam", "maps"), QuickAccessList.editable(emptyList(), listOf("cam", "maps"), setOf("cam", "maps"), 5))
    }

    @Test
    fun `chosen none stays none`() {
        val none = listOf(QuickAccessList.NONE)
        assertEquals(none, QuickAccessList.editable(none, listOf("cam"), setOf("cam"), 5))
    }
}
