package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey

/**
 * All navigation rules in one place. Screens call these intent-named methods
 * ("openSettings") instead of editing the back stack themselves, so the
 * information architecture lives here, not scattered across screens.
 *
 * Rule from the spec: max depth is home → settings → category, so every
 * setting is at most 2 taps from home, and home is always at the bottom.
 * Music goes deeper (home → music → album → now playing → up next), but
 * every music screen has the mini player, so now playing is always one tap.
 */
class Navigator(private val backStack: MutableList<NavKey>) {

    val current: NavKey get() = backStack.last()

    fun open(route: NavKey) {
        if (current == route) return
        backStack.add(route)
    }

    /** Returns false at home (nothing to go back to). */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    /** Pressing the Home button, or a fresh start: clear everything above home. */
    fun goHome() {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    fun openAllApps(focusSearch: Boolean = false) = replaceAboveHome(AllAppsRoute(focusSearch))

    fun openSettings() {
        if (current is SettingsRoute) return
        replaceAboveHome(SettingsRoute)
    }

    fun openMusic() = replaceAboveHome(MusicRoute)

    /** Now playing, from inside the app. Doesn't stack a second copy. */
    fun openNowPlaying() {
        if (current is NowPlayingRoute) return
        val existing = backStack.indexOf(NowPlayingRoute)
        if (existing >= 0) {
            // Already open further down (e.g. now playing → artist → album): go back to it.
            while (backStack.lastIndex > existing) backStack.removeAt(backStack.lastIndex)
        } else {
            open(NowPlayingRoute)
        }
    }

    /**
     * Now playing, from outside (the media notification): music hub
     * underneath, so Back lands somewhere sensible.
     */
    fun showNowPlayingFromOutside() {
        replaceAboveHome(MusicRoute)
        backStack.add(NowPlayingRoute)
    }

    /** The circled arrow: forward to all apps from home, otherwise back. */
    fun onArrow() {
        if (current is HomeRoute) openAllApps() else back()
    }

    private fun replaceAboveHome(route: NavKey) {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        backStack.add(route)
    }
}
