package app.duenorth.launcher.feature.music

import org.junit.Assert.assertEquals
import org.junit.Test

/** The pivot row holds every word twice, but you only ever see each one once. */
class PivotWordAlphaTest {

    private val words = listOf("now playing", "up next", "lyrics")

    private fun shownAt(page: Int) = (0 until words.size * 2)
        .filter { pivotWordAlpha(it, page.toFloat(), words.size) == 1f }
        .map { words[it % words.size] }

    @Test
    fun `each page shows every word once, starting with its own`() {
        assertEquals(listOf("now playing", "up next", "lyrics"), shownAt(0))
        assertEquals(listOf("up next", "lyrics", "now playing"), shownAt(1))
        assertEquals(listOf("lyrics", "now playing", "up next"), shownAt(2))
    }

    @Test
    fun `the other copies are fully hidden at rest`() {
        for (page in words.indices) {
            val total = (0 until words.size * 2).map { pivotWordAlpha(it, page.toFloat(), words.size) }.sum()
            assertEquals(words.size.toFloat(), total, 0.001f)
        }
    }

    @Test
    fun `mid-swipe, a word fades out as its repeat fades in`() {
        for (step in 0..20) {
            val position = step / 10f
            for (word in words.indices) {
                val both = pivotWordAlpha(word, position, words.size) + pivotWordAlpha(word + words.size, position, words.size)
                assertEquals(1f, both, 0.001f)
            }
        }
    }
}
