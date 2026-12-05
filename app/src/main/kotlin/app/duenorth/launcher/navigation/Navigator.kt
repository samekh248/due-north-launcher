package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey

/**
 * All navigation rules in one place. Screens call these intent-named methods
 * ("openSettings") instead of editing the back stack themselves, so the
 * information architecture lives here, not scattered across screens.
 *
 * Rule from the spec: max depth is home → settings → category, so every
 * destination is at most 2 taps from home, and home is always at the bottom.
 */
class Navigator(private val backStack: MutableList<NavKey>) {

    val current: NavKey get() = backStack.last()

    /**
     * True if the last move went back (or home). Screens use it to make
     * their rows rise in from the left instead of the right.
     * Written before the back stack changes, so it's current when the UI redraws.
     */
    var lastMoveWasBack: Boolean = false
        private set

    fun open(route: NavKey) {
        if (current == route) return
        lastMoveWasBack = false
        backStack.add(route)
    }

    /** Returns false at home (nothing to go back to). */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        lastMoveWasBack = true
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    /** Pressing the Home button, or a fresh start: clear everything above home. */
    fun goHome() {
        if (backStack.size > 1) lastMoveWasBack = true
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    fun openAllApps(focusSearch: Boolean = false) = replaceAboveHome(AllAppsRoute(focusSearch))

    fun openSettings() {
        if (current is SettingsRoute) return
        replaceAboveHome(SettingsRoute)
    }

    /** The search button on settings screens: home → settings → search (still 2 deep). */
    fun openSettingsSearch() {
        if (current is SettingsSearchRoute) return
        replaceAboveHome(SettingsRoute, SettingsSearchRoute)
    }

    /** The circled arrow: forward to all apps from home, otherwise back. */
    fun onArrow() {
        if (current is HomeRoute) openAllApps() else back()
    }

    private fun replaceAboveHome(vararg routes: NavKey) {
        lastMoveWasBack = false
        // Edit the list in one go where possible, so the UI sees one change.
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        backStack.addAll(routes)
    }
}
