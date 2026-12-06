package app.duenorth.launcher.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SavedListTest {

    @Test
    fun `adding appends once, with no limit`() {
        var list = emptyList<String>()
        listOf("a", "b", "c", "d", "e", "b").forEach { list = SavedList.add(list, it) }
        assertEquals(listOf("a", "b", "c", "d", "e"), list)
    }

    @Test
    fun `moving up swaps with the one above, and the first stays put`() {
        val list = listOf("a", "b", "c")
        assertEquals(listOf("a", "c", "b"), SavedList.moveUp(list, "c"))
        assertEquals(list, SavedList.moveUp(list, "a"))
        assertEquals(list, SavedList.moveUp(list, "missing"))
    }

    @Test
    fun `removing drops just that app`() {
        assertEquals(listOf("a", "c"), SavedList.remove(listOf("a", "b", "c"), "b"))
    }

    @Test
    fun `saved text round trips and tolerates junk`() {
        val list = listOf("org.thoughtcrime.securesms/.RoutingActivity", "com.whatsapp/.Main")
        assertEquals(list, SavedList.decode(SavedList.encode(list)))
        assertEquals(listOf("a", "b"), SavedList.decode(" a, ,b,a "))
        assertEquals(emptyList<String>(), SavedList.decode(null))
        assertEquals(emptyList<String>(), SavedList.decode(""))
    }

    @Test
    fun `resolve keeps the saved order and skips uninstalled apps`() {
        val installed = listOf("c", "a", "b")
        assertEquals(listOf("b", "a"), SavedList.resolve(listOf("b", "gone", "a"), installed) { it })
    }

    @Test
    fun `toggle adds a missing key and removes a present one`() {
        assertEquals(listOf("a", "b"), SavedList.toggle(listOf("a"), "b"))
        assertEquals(listOf("a"), SavedList.toggle(listOf("a", "b"), "b"))
    }
}
