package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey
import app.duenorth.launcher.core.designsystem.components.ShellChrome

/**
 * Describes the shell (title, ghost word, section, arrow) for each
 * destination. A pure function of the route, so the shell can animate between any two.
 *
 * Home has no title: the faint day word behind the rows is enough.
 * Every other screen names itself with the big lowercase title.
 */
fun shellChromeFor(route: NavKey, dayWord: String, showGhostWord: Boolean): ShellChrome {
    fun ghost(word: String) = word.takeIf { showGhostWord }
    return when (route) {
        is AllAppsRoute -> ShellChrome(
            title = "apps", arrowPointsBack = true, arrowLabel = "back to home",
        )
        is NowPlayingRoute -> ShellChrome(
            title = "music", section = "now playing", arrowPointsBack = true, arrowLabel = "back to home",
        )
        is SettingsRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost("due north"),
            arrowPointsBack = true, arrowLabel = "back to home",
        )
        is SettingsCategoryRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost(route.category.label),
            section = route.category.label, arrowPointsBack = true, arrowLabel = "back to settings",
        )
        else -> ShellChrome( // HomeRoute
            title = null, ghostWord = ghost(dayWord), arrowPointsBack = false, arrowLabel = "all apps",
        )
    }
}
