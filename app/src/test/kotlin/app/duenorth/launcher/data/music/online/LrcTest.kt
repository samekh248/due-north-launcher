package app.duenorth.launcher.data.music.online

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcTest {

    @Test
    fun `reads stamps, tags and repeated lines`() {
        val lines = Lrc.parse(
            """
            [ar: harbor & pine]
            [00:12.30] northern lights over the bay
            [00:17.85][01:42.10] and i'm almost home
            [00:20] [no comment] stays in the text
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                LyricLine(12_300, "northern lights over the bay"),
                LyricLine(17_850, "and i'm almost home"),
                LyricLine(20_000, "[no comment] stays in the text"),
                LyricLine(102_100, "and i'm almost home"),
            ),
            lines,
        )
    }

    @Test
    fun `three digit fractions are milliseconds`() {
        assertEquals(listOf(LyricLine(61_005, "x")), Lrc.parse("[01:01.005]x"))
    }

    @Test
    fun `current line is the last one that has started`() {
        val lyrics = Lyrics(listOf(LyricLine(1_000, "a"), LyricLine(5_000, "b"), LyricLine(9_000, "c")), synced = true)
        assertEquals(-1, lyrics.lineAt(500))
        assertEquals(0, lyrics.lineAt(1_000))
        assertEquals(1, lyrics.lineAt(8_999))
        assertEquals(2, lyrics.lineAt(60_000))
    }

    @Test
    fun `plain lyrics squeeze blank runs`() {
        assertEquals(listOf("one", "", "two"), Lrc.plain("\n\none\n\n\n two \n").map { it.text }.dropLastWhile { it.isEmpty() })
    }
}
