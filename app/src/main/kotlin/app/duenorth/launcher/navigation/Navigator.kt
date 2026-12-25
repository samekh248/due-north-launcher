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
 *
 * A music mode (see LauncherMode) swaps what sits at the bottom of the stack (the "root"):
 *
 *   home mode    [home] ─ all apps / settings / music …
 *   music mode   [music] ─ all apps / settings / album …
 *
 * Everything else ("go home", "back", the arrow) works on whatever the root
 * is, so the rest of the app doesn't need to know which mode is on.
 */
class Navigator(private val backStack: MutableList<NavKey>) {

    val current: NavKey get() = backStack.last()

    /** The bottom of the stack: home, or the music hub in a music mode. */
    val root: NavKey get() = backStack.first()

    /** True on the root screen (nothing to go back to). */
    val atRoot: Boolean get() = backStack.size == 1

    /**
     * Switched to or from a music mode: put the right screen at the bottom of
     * the stack. Screens above it stay, so the settings you were changing
     * stay open; Back now lands on the new root.
     */
    fun setRoot(route: NavKey) {
        if (root == route) return
        // [music, now playing] → [home, music, now playing]: the hub was the root, so
        // the music screens above it would lose it. Keep it, one level up.
        if (root == MusicRoute && backStack.getOrNull(1).isInsideMusic()) backStack.add(1, MusicRoute)
        backStack[0] = route
        // [home, music] → [music, music]: drop the copy above the new root.
        if (backStack.size > 1 && backStack[1] == route) backStack.removeAt(1)
    }

    fun open(route: NavKey) {
        if (current == route) return
        backStack.add(route)
    }

    /** Returns false at the root (nothing to go back to). */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    /** Pressing the Home button, or a fresh start: clear everything above the root. */
    fun goHome() {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    fun openAllApps(focusSearch: Boolean = false) = replaceAboveRoot(AllAppsRoute(focusSearch))

    /** All apps as a picker: tap one to add it to quick access (from a "+" bubble). */
    fun pickQuickAccessApp() = replaceAboveRoot(AllAppsRoute(pickForQuickAccess = true))

    fun openSettings() {
        if (current is SettingsRoute) return
        replaceAboveRoot(SettingsRoute)
    }

    fun openMusic() = replaceAboveRoot(MusicRoute)

    /**
     * Now playing, from inside the app. Doesn't stack a second copy.
     *
     * Straight from home (the music row, while something plays) the music hub goes
     * underneath, so Back walks up through music instead of skipping it:
     *
     *   home ─▶ now playing ─(back)─▶ music hub ─(back)─▶ home
     */
    fun openNowPlaying() {
        if (current is NowPlayingRoute) return
        val existing = backStack.indexOf(NowPlayingRoute)
        if (existing >= 0) {
            // Already open further down (e.g. now playing → artist → album): go back to it.
            while (backStack.lastIndex > existing) backStack.removeAt(backStack.lastIndex)
        } else {
            if (atRoot) open(MusicRoute) // does nothing when the hub is the root
            open(NowPlayingRoute)
        }
    }

    /**
     * Now playing, from outside (the media notification): music hub
     * underneath, so Back lands somewhere sensible.
     */
    fun showNowPlayingFromOutside() {
        replaceAboveRoot(MusicRoute)
        backStack.add(NowPlayingRoute)
    }

    /** The circled arrow: forward to all apps from the root, otherwise back. */
    fun onArrow() {
        if (atRoot) openAllApps() else back()
    }

    /** Clears everything above the root, then opens [route] (unless it *is* the root). */
    private fun replaceAboveRoot(route: NavKey) {
        goHome()
        if (root != route) backStack.add(route)
    }
}

/** The screens you reach from the music hub, which should always have it somewhere below them. */
private fun NavKey?.isInsideMusic(): Boolean = when (this) {
    is NowPlayingRoute, is AlbumRoute, is ArtistRoute, is PlaylistRoute, is DownloadsRoute, is ActiveDownloadsRoute -> true
    else -> false
}
