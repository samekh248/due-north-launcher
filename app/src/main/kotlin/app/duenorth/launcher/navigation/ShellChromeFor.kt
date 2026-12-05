package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey
import app.duenorth.launcher.core.designsystem.components.ShellChrome

/**
 * Describes the shell (title, ghost word, arrow) for each destination.
 * A pure function of the route, so the shell can animate between any two.
 */
fun shellChromeFor(route: NavKey, dayWord: String, showGhostWord: Boolean): ShellChrome {
    fun ghost(word: String) = word.takeIf { showGhostWord }
    return when (route) {
        is AllAppsRoute -> ShellChrome(
            title = "apps", ghostWord = ghost("a–z"), depth = 1, arrowPointsBack = true, arrowLabel = "back to home",
        )
        is NowPlayingRoute -> ShellChrome(
            title = "music", ghostWord = ghost("playing"), depth = 1, arrowPointsBack = true, arrowLabel = "back to home",
        )
        is SettingsRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost("all"), depth = 1,
            arrowPointsBack = true, arrowLabel = "back to home",
        )
        is SettingsCategoryRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost(route.category.label), depth = 2,
            arrowPointsBack = true, arrowLabel = "back to settings",
        )
        else -> ShellChrome( // HomeRoute
            title = "due north", ghostWord = ghost(dayWord), depth = 0, arrowPointsBack = false, arrowLabel = "all apps",
        )
    }
}
