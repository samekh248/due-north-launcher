package app.duenorth.launcher.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecodeTest {

    @Test
    fun `every letter holds as a symbol first, and is real by the end`() {
        for (row in 0..20) for (length in listOf(1, 5, 40)) for (index in 0 until length) {
            val at = Decode.settlesAtMs(row, index, length)
            assertTrue(at >= DueNorthMotion.DECODE_HOLD_MS)
            assertTrue(at <= Decode.TOTAL_MS)
        }
    }

    @Test
    fun `a word settles roughly left to right, and lower rows later`() {
        assertTrue(Decode.settlesAtMs(0, 0, 8) < Decode.settlesAtMs(0, 7, 8))
        // The same luck can't hide the stagger over many letters.
        fun average(row: Int) = (0 until 40).map { Decode.settlesAtMs(row, it, 40) }.average()
        assertTrue(average(0) < average(6))
    }

    @Test
    fun `symbols flicker, but hold still within a beat`() {
        assertEquals(Decode.glyphAt(0f, "music", 3), Decode.glyphAt(0f, "music", 3))
        val seen = (0 until 10).map { Decode.glyphAt(it * DueNorthMotion.DECODE_FLICKER_MS.toFloat(), "music", 3) }
        assertNotEquals(1, seen.distinct().size)
        assertTrue(seen.all { it in Decode.GLYPHS })
    }

    @Test
    fun `it stays quick`() {
        assertTrue(Decode.TOTAL_MS <= 1_000)
    }
}
