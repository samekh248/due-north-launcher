package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey
import app.duenorth.launcher.feature.settings.SettingsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The information architecture rules, checked without any UI. */
class NavigatorTest {

    private val stack = mutableListOf<NavKey>(HomeRoute)
    private val navigator = Navigator(stack)

    @Test
    fun `arrow opens all apps from home and goes back elsewhere`() {
        navigator.onArrow()
        assertEquals(listOf(HomeRoute, AllAppsRoute()), stack)
        navigator.onArrow()
        assertEquals(listOf<NavKey>(HomeRoute), stack)
    }

    @Test
    fun `settings is always one level above home`() {
        navigator.openAllApps()
        navigator.openSettings()
        assertEquals(listOf(HomeRoute, SettingsRoute), stack)
    }

    @Test
    fun `category is at most two taps deep and home clears it`() {
        navigator.openSettings()
        navigator.open(SettingsCategoryRoute(SettingsCategory.Look))
        assertEquals(3, stack.size)
        navigator.goHome()
        assertEquals(listOf<NavKey>(HomeRoute), stack)
    }

    @Test
    fun `back at home does nothing`() {
        assertFalse(navigator.back())
        assertEquals(listOf<NavKey>(HomeRoute), stack)
    }

    @Test
    fun `now playing from the notification has the music hub under it`() {
        navigator.openSettings()
        navigator.showNowPlayingFromOutside()
        assertEquals(listOf(HomeRoute, MusicRoute, NowPlayingRoute), stack)
        navigator.back()
        assertEquals(listOf(HomeRoute, MusicRoute), stack)
    }

    @Test
    fun `now playing from home goes back to the music hub, then home`() {
        navigator.openNowPlaying()
        assertEquals(listOf(HomeRoute, MusicRoute, NowPlayingRoute), stack)
        navigator.onArrow()
        assertEquals(listOf(HomeRoute, MusicRoute), stack)
        navigator.onArrow()
        assertEquals(listOf<NavKey>(HomeRoute), stack)
    }

    @Test
    fun `now playing from an album goes back to the album`() {
        val album = AlbumRoute("1", "from the road", "harbor & pine")
        navigator.openMusic()
        navigator.open(album)
        navigator.openNowPlaying()
        assertEquals(listOf(HomeRoute, MusicRoute, album, NowPlayingRoute), stack)
    }

    // ── Music only: the music hub takes home's place at the bottom ──

    private fun musicOnly() = Navigator(mutableListOf<NavKey>(MusicRoute))

    @Test
    fun `music only - the arrow opens all apps from the hub, and home clears back to it`() {
        val stack = mutableListOf<NavKey>(MusicRoute)
        val nav = Navigator(stack)
        nav.onArrow()
        assertEquals(listOf(MusicRoute, AllAppsRoute()), stack)
        nav.openSettings()
        nav.open(SettingsCategoryRoute(SettingsCategory.Home))
        nav.goHome()
        assertEquals(listOf<NavKey>(MusicRoute), stack)
        assertFalse(nav.back())
    }

    @Test
    fun `music only - opening music never stacks a second hub`() {
        val nav = musicOnly()
        nav.openSettings()
        nav.openMusic()
        assertEquals(listOf<NavKey>(MusicRoute), listOf(nav.current))
        assertTrue(nav.atRoot)
    }

    @Test
    fun `music only - now playing from the notification sits right on the hub`() {
        val stack = mutableListOf<NavKey>(MusicRoute)
        val nav = Navigator(stack)
        nav.showNowPlayingFromOutside()
        assertEquals(listOf(MusicRoute, NowPlayingRoute), stack)
    }

    @Test
    fun `switching music only on keeps settings open and back lands on music`() {
        navigator.openSettings()
        navigator.open(SettingsCategoryRoute(SettingsCategory.Home))
        navigator.setRoot(MusicRoute)
        assertEquals(listOf(MusicRoute, SettingsRoute, SettingsCategoryRoute(SettingsCategory.Home)), stack)
        navigator.goHome()
        assertEquals(listOf<NavKey>(MusicRoute), stack)
        // And off again: home comes back underneath.
        navigator.openSettings()
        navigator.setRoot(HomeRoute)
        assertEquals(listOf(HomeRoute, SettingsRoute), stack)
    }

    @Test
    fun `switching music only on from inside music drops the duplicate hub`() {
        navigator.openMusic()
        navigator.openNowPlaying()
        navigator.setRoot(MusicRoute)
        assertEquals(listOf(MusicRoute, NowPlayingRoute), stack)
    }

    @Test
    fun `music only - now playing opens right on the hub`() {
        val stack = mutableListOf<NavKey>(MusicRoute)
        Navigator(stack).openNowPlaying()
        assertEquals(listOf(MusicRoute, NowPlayingRoute), stack)
    }

    @Test
    fun `switching music only off from inside music keeps the hub under it`() {
        val stack = mutableListOf<NavKey>(MusicRoute)
        val nav = Navigator(stack)
        nav.openNowPlaying()
        nav.setRoot(HomeRoute)
        assertEquals(listOf(HomeRoute, MusicRoute, NowPlayingRoute), stack)
    }

    @Test
    fun `now playing is never stacked twice`() {
        navigator.openMusic()
        navigator.openNowPlaying()
        navigator.open(ArtistRoute("vela"))
        navigator.openNowPlaying()
        assertEquals(listOf(HomeRoute, MusicRoute, NowPlayingRoute), stack)
    }
}
