package app.duenorth.launcher.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Your scrolling text: only on home, tidied onto one lowercase line. */
class ShellChromeForTest {

    @Test
    fun `home shows your scrolling text, lowercase and on one line`() {
        val chrome = shellChromeFor(HomeRoute, dayWord = "sunday", showGhostWord = true, marqueeText = "  Good\nMorning,   Dustin ")
        assertEquals("good morning, dustin", chrome.marquee)
    }

    @Test
    fun `blank text shows nothing`() {
        assertNull(shellChromeFor(HomeRoute, dayWord = "sunday", showGhostWord = true, marqueeText = " \n ").marquee)
    }

    @Test
    fun `other screens never scroll it`() {
        assertNull(shellChromeFor(SettingsRoute, dayWord = "sunday", showGhostWord = true, marqueeText = "hello").marquee)
        assertNull(shellChromeFor(AllAppsRoute(), dayWord = "sunday", showGhostWord = true, marqueeText = "hello").marquee)
    }

    @Test
    fun `it stays when the ghost word is off`() {
        val chrome = shellChromeFor(HomeRoute, dayWord = "sunday", showGhostWord = false, marqueeText = "hello")
        assertNull(chrome.ghostWord)
        assertEquals("hello", chrome.marquee)
    }
}
