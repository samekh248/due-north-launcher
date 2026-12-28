package app.duenorth.launcher.feature.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Now playing's words stay put: only the highlight moves, and all of them always fit. */
class PlayerPivotsTest {

    @Test
    fun `at rest only the current word is lit`() {
        assertEquals(listOf(0f, 1f, 0f), (0..2).map { pivotHighlight(it, position = 1f) })
    }

    @Test
    fun `mid-swipe the highlight passes from one word to the next`() {
        assertEquals(listOf(0.75f, 0.25f, 0f), (0..2).map { pivotHighlight(it, position = 0.25f) })
    }

    @Test
    fun `words keep their full size when there is room`() {
        assertEquals(1f, largestScaleThatFits(room = 360f) { 352f * it }, 0f)
    }

    @Test
    fun `words shrink just enough when there is not`() {
        val scale = largestScaleThatFits(room = 300f) { 352f * it }
        assertTrue(352f * scale <= 300f)
        assertTrue(352f * (scale + 0.021f) > 300f)
    }
}
