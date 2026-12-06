package app.duenorth.launcher.data.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class MessagingAppsTest {

    @Test
    fun `adding appends once, with no limit`() {
        var list = emptyList<String>()
        listOf("a", "b", "c", "d", "e", "b").forEach { list = MessagingApps.add(list, it) }
        assertEquals(listOf("a", "b", "c", "d", "e"), list)
    }

    @Test
    fun `moving up swaps with the one above, and the first stays put`() {
        val list = listOf("a", "b", "c")
        assertEquals(listOf("a", "c", "b"), MessagingApps.moveUp(list, "c"))
        assertEquals(list, MessagingApps.moveUp(list, "a"))
        assertEquals(list, MessagingApps.moveUp(list, "missing"))
    }

    @Test
    fun `removing drops just that app`() {
        assertEquals(listOf("a", "c"), MessagingApps.remove(listOf("a", "b", "c"), "b"))
    }

    @Test
    fun `saved text round trips and tolerates junk`() {
        val list = listOf("org.thoughtcrime.securesms/.RoutingActivity", "com.whatsapp/.Main")
        assertEquals(list, MessagingApps.decode(MessagingApps.encode(list)))
        assertEquals(listOf("a", "b"), MessagingApps.decode(" a, ,b,a "))
        assertEquals(emptyList<String>(), MessagingApps.decode(null))
        assertEquals(emptyList<String>(), MessagingApps.decode(""))
    }

    @Test
    fun `resolve keeps the saved order and skips uninstalled apps`() {
        val installed = listOf("c", "a", "b")
        assertEquals(listOf("b", "a"), MessagingApps.resolve(listOf("b", "gone", "a"), installed) { it })
    }
}
