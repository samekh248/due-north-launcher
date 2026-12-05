package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey
import app.duenorth.launcher.core.designsystem.components.BottomBar
import app.duenorth.launcher.core.designsystem.components.ShellChrome

/**
 * Describes the shell (title, ghost word, section, arrow, bottom bar) for each
 * destination. A pure function of the route, so the shell can animate between any two.
 *
 * Home, all apps and now playing are one "panorama" (as in the R7 mockup):
 * the title stays "due north" and slides left one step, and the section word
 * under it says where you are. Settings is its own space with its own title.
 */
fun shellChromeFor(route: NavKey, dayWord: String, showGhostWord: Boolean): ShellChrome {
    fun ghost(word: String) = word.takeIf { showGhostWord }
    return when (route) {
        is AllAppsRoute -> ShellChrome(
            title = "due north", section = if (route.focusSearch) "search" else "apps", parallax = 1,
            arrowPointsBack = true, arrowLabel = "back to home",
        )
        is NowPlayingRoute -> ShellChrome(
            title = "due north", section = "now playing", parallax = 1,
            arrowPointsBack = true, arrowLabel = "back to home",
        )
        is SettingsRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost("due north"),
            arrowPointsBack = true, arrowLabel = "back to home", bottomBar = BottomBar.Settings,
        )
        is SettingsCategoryRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost(route.category.label),
            section = route.category.label, arrowPointsBack = true, arrowLabel = "back to settings",
            bottomBar = BottomBar.Settings,
        )
        is SettingsSearchRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost("search"),
            section = "search", arrowPointsBack = true, arrowLabel = "back to settings",
            bottomBar = BottomBar.Settings,
        )
        else -> ShellChrome( // HomeRoute
            title = "due north", ghostWord = ghost(dayWord), arrowPointsBack = false, arrowLabel = "all apps",
        )
    }
}
