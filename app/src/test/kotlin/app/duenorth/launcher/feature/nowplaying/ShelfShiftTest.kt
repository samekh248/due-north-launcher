package app.duenorth.launcher.feature.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which way the record shelf slides when the song changes: +1 forward, −1 back. */
class ShelfShiftTest {

    @Test
    fun `the first song just appears`() {
        assertEquals(0, shelfShift(leftId = null, leftPosition = 0, position = 3, previousId = "a", nextId = "c"))
    }

    @Test
    fun `next and previous slide one place`() {
        assertEquals(1, shelfShift("a", leftPosition = 1, position = 2, previousId = "a", nextId = "c"))
        assertEquals(-1, shelfShift("c", leftPosition = 3, position = 2, previousId = "a", nextId = "c"))
    }

    @Test
    fun `repeat all - from the last song to the first is still forward`() {
        // d (4 of 4) ends, a (1 of 4) starts: d is now the previous cover.
        assertEquals(1, shelfShift("d", leftPosition = 4, position = 1, previousId = "d", nextId = "b"))
        // ...and back again from the first to the last.
        assertEquals(-1, shelfShift("a", leftPosition = 1, position = 4, previousId = "c", nextId = "a"))
    }

    @Test
    fun `a jump further along goes by position in the queue`() {
        assertEquals(1, shelfShift("a", leftPosition = 1, position = 7, previousId = "f", nextId = "h"))
        assertEquals(-1, shelfShift("g", leftPosition = 7, position = 2, previousId = "a", nextId = "c"))
    }

    @Test
    fun `two songs on repeat go by position, as each is both next and previous`() {
        assertEquals(1, shelfShift("a", leftPosition = 1, position = 2, previousId = "a", nextId = "a"))
        assertEquals(-1, shelfShift("b", leftPosition = 2, position = 1, previousId = "b", nextId = "b"))
    }
}
