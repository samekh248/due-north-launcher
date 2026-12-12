package app.duenorth.launcher.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SportyWordsTest {

    private val green = AccentColor.Lime.color // workout's default accent, #8cbf26

    @Test
    fun `the day word is the mode's green, faint`() {
        val day = SportyWords.day(green)
        assertEquals(green.red, day.red, 0.01f)
        assertEquals(green.green, day.green, 0.01f)
        assertEquals(green.blue, day.blue, 0.01f)
        assertEquals(SportyWords.DAY_ALPHA, day.alpha, 0.01f) // alpha is stored in 8 bits: 0.30 comes back as 0.298 or 0.302
    }

    @Test
    fun `the scrolling text is the timer digits' lime, a little yellower than the green`() {
        val marquee = SportyWords.marquee(green)
        val lime = limeOf(green)
        // Channel by channel with a little slack: copy(alpha) can round the colour a hair.
        assertEquals(lime.red, marquee.red, 0.01f)
        assertEquals(lime.green, marquee.green, 0.01f)
        assertEquals(lime.blue, marquee.blue, 0.01f)
        assertEquals(SportyWords.MARQUEE_ALPHA, marquee.alpha, 0.01f) // alpha is stored in 8 bits: 0.30 comes back as 0.298 or 0.302
        // More red and more green than the accent: a step towards yellow.
        assertTrue(marquee.red > green.red)
        assertTrue(marquee.green > green.green)
    }
}
