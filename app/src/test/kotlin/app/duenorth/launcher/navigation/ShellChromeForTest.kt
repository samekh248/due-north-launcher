package app.duenorth.launcher.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `music only - the hub's arrow points forward to all apps, settings is in quick access`() {
        val hub = shellChromeFor(MusicRoute, dayWord = "sunday", showGhostWord = true, musicOnly = true)
        assertFalse(hub.arrowPointsBack)
        assertEquals("all apps", hub.arrowLabel)
        // Settings is quick access's last bubble, so no gear...
        assertFalse(hub.settingsShortcut)
        // ...unless quick access is switched off: then the gear is the way to settings.
        assertTrue(shellChromeFor(MusicRoute, "sunday", true, musicOnly = true, quickAccessOn = false).settingsShortcut)
        assertEquals("back to music", shellChromeFor(AllAppsRoute(), "sunday", true, musicOnly = true).arrowLabel)
        // Normally the hub is a screen above home: arrow back, no gear.
        val normal = shellChromeFor(MusicRoute, dayWord = "sunday", showGhostWord = true)
        assertTrue(normal.arrowPointsBack)
        assertFalse(normal.settingsShortcut)
        // Deeper music screens never show the gear.
        assertFalse(shellChromeFor(NowPlayingRoute, "sunday", true, musicOnly = true, quickAccessOn = false).settingsShortcut)
    }

    @Test
    fun `workout's sporty face reaches home's header, nowhere else`() {
        assertTrue(shellChromeFor(HomeRoute, "sunday", true, sportyHome = true).sporty)
        assertFalse(shellChromeFor(HomeRoute, "sunday", true).sporty)
        assertFalse(shellChromeFor(SettingsRoute, "sunday", true, sportyHome = true).sporty)
    }

    @Test
    fun `now playing puts the arrow under its cover, and only when there is one`() {
        val harbor = MusicChrome(artist = "Harbor & Pine")
        val cover = shellChromeFor(NowPlayingRoute, "sunday", true, music = harbor.copy(coverShown = true))
        assertTrue(cover.arrowUnderCover)
        assertNull(cover.ghostWord)
        // Another app is playing: no cover, so the arrow stays and the artist's name shows.
        val remote = shellChromeFor(NowPlayingRoute, "sunday", true, music = harbor)
        assertFalse(remote.arrowUnderCover)
        assertEquals("harbor & pine", remote.ghostWord)
        // The cover belongs to now playing: other screens keep the arrow at the top.
        assertFalse(shellChromeFor(MusicRoute, "sunday", true, music = harbor.copy(coverShown = true)).arrowUnderCover)
    }
}
