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
}
