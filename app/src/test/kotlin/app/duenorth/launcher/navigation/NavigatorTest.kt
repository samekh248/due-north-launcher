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
    fun `settings search sits above settings and is two deep`() {
        navigator.openAllApps()
        navigator.openSettingsSearch()
        assertEquals(listOf(HomeRoute, SettingsRoute, SettingsSearchRoute), stack)
    }

    @Test
    fun `navigator remembers which way the last move went`() {
        navigator.openSettings()
        assertFalse(navigator.lastMoveWasBack)
        navigator.back()
        assertTrue(navigator.lastMoveWasBack)
    }
}
