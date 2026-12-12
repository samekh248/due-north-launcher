package app.duenorth.launcher.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SportyWordsTest {

    private val green = AccentColor.Lime.color // workout's default accent, #8cbf26

    @Test
    fun `the day word is the mode's green, faint`() {
        val day = SportyWords.day(green)
        assertEquals(green.copy(alpha = 1f), day.copy(alpha = 1f))
        assertEquals(SportyWords.DAY_ALPHA, day.alpha, 0.001f)
    }

    @Test
    fun `the scrolling text is the timer digits' lime, a little yellower than the green`() {
        val marquee = SportyWords.marquee(green)
        assertEquals(limeOf(green), marquee.copy(alpha = 1f))
        assertEquals(SportyWords.MARQUEE_ALPHA, marquee.alpha, 0.001f)
        // More red and more green than the accent: a step towards yellow.
        assertTrue(marquee.red > green.red)
        assertTrue(marquee.green > green.green)
    }
}
