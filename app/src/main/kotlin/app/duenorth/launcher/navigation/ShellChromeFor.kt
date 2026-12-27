package app.duenorth.launcher.navigation

import androidx.compose.runtime.FloatState
import androidx.navigation3.runtime.NavKey
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.core.designsystem.components.ShellChrome
import app.duenorth.launcher.feature.music.MusicPivot

/**
 * The music state the shell needs: which hub pivot is showing, how far the
 * hub has scrolled right now ([panorama], for the parallax), and who's playing.
 */
data class MusicChrome(
    val pivot: Int = 0,
    val artist: String? = null,
    /** The playing song's title (Due North's own player), or null. */
    val song: String? = null,
    val panorama: FloatState? = null,
    /** Now playing shows its full-width cover (a song in our own player), so the arrow goes under it. */
    val coverShown: Boolean = false,
)

/**
 * Describes the shell (title, ghost word, section, arrow) for each
 * destination. A pure function of the route, so the shell can animate between any two.
 *
 * Home has no title: the faint day word behind the rows is enough.
 * Every other screen names itself with the big lowercase title.
 *
 * [musicOnly]: the mode you're in opens to the music hub, which stands in
 * for home (see LauncherMode). Its arrow points forward to all apps, like home's, and "back
 * to home" becomes "back to music". Settings is the last bubble of quick
 * access (hold the arrow); only with quick access switched off
 * ([quickAccessOn] false) does a gear beside the arrow stand in for it.
 */
fun shellChromeFor(
    route: NavKey,
    dayWord: String,
    showGhostWord: Boolean,
    marqueeText: String = "",
    music: MusicChrome = MusicChrome(),
    musicOnly: Boolean = false,
    quickAccessOn: Boolean = true,
    /** Home is drawn in the sporty face (workout mode): its header and scrolling text follow. */
    sportyHome: Boolean = false,
): ShellChrome {
    fun ghost(word: String?) = word?.lowercase()?.takeIf { showGhostWord }
    val backToRoot = if (musicOnly) "back to music" else "back to home"
    // The music screens' header: while a song is loaded, "artist · song" scrolls
    // across the top in the style of home's scrolling text, in place of the
    // "music" title. Nothing loaded: the plain "music" title, as before.
    val playingLine = if (music.artist != null && music.song != null) homeMarquee("${music.artist} · ${music.song}") else null
    val musicTitle = if (playingLine == null) "music" else null
    return when (route) {
        is AllAppsRoute -> ShellChrome(
            title = "apps", arrowPointsBack = true, arrowLabel = backToRoot,
            // Picking for quick access: say so under the title, so a tap's meaning is clear.
            section = if (route.pickForQuickAccess) "add to quick access" else null,
        )
        // Music: the hub's ghost word is the pivot you're on. The title and the
        // ghost word follow your swipe at their own speeds (panorama parallax).
        is MusicRoute -> ShellChrome(
            title = musicTitle, compactTitle = true, marquee = playingLine, ghostWord = ghost(MusicPivot.entries.getOrElse(music.pivot) { MusicPivot.Home }.label),
            parallax = music.pivot,
            titleStep = MusicMotion.PanoramaTitleStep,
            ghostStep = MusicMotion.PanoramaGhostStep,
            liveParallax = music.panorama,
            arrowPointsBack = !musicOnly, arrowLabel = if (musicOnly) "all apps" else "back to home",
            settingsShortcut = musicOnly && !quickAccessOn,
            // The mode dots sit wherever you land when you press Home.
            showModeDots = musicOnly,
        )
        is AlbumRoute -> ShellChrome(
            title = musicTitle, compactTitle = true, marquee = playingLine, ghostWord = ghost(route.artist),
            arrowPointsBack = true, arrowLabel = "back",
        )
        is ArtistRoute -> ShellChrome(
            title = musicTitle, compactTitle = true, marquee = playingLine, ghostWord = ghost(route.name),
            arrowPointsBack = true, arrowLabel = "back",
        )
        is DownloadsRoute -> ShellChrome(
            title = musicTitle, compactTitle = true, marquee = playingLine, ghostWord = ghost("downloads"),
            arrowPointsBack = true, arrowLabel = "back",
        )
        is ActiveDownloadsRoute -> ShellChrome(
            title = musicTitle, compactTitle = true, marquee = playingLine, ghostWord = ghost("downloading"),
            arrowPointsBack = true, arrowLabel = "back",
        )
        is PlaylistRoute -> ShellChrome(
            title = musicTitle, compactTitle = true, marquee = playingLine, ghostWord = ghost(route.name),
            arrowPointsBack = true, arrowLabel = "back",
        )
        // Now playing: no title or section word (its own pivots say "now playing").
        // The cover fills the top of the screen, so there's no ghost word and the arrow
        // moves down under it. With no cover (another app is playing, or nothing), the
        // arrow stays put and the artist's name drifts behind.
        is NowPlayingRoute -> ShellChrome(
            title = null, ghostWord = if (music.coverShown) null else ghost(music.artist), ghostDrift = true,
            arrowUnderCover = music.coverShown,
            arrowPointsBack = true, arrowLabel = "back",
        )
        is SettingsRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost("due north"),
            arrowPointsBack = true, arrowLabel = backToRoot,
        )
        is SettingsCategoryRoute -> ShellChrome(
            title = "settings", compactTitle = true, ghostWord = ghost(route.category.label),
            section = route.category.label, arrowPointsBack = true, arrowLabel = "back to settings",
        )
        else -> ShellChrome( // HomeRoute
            title = null, ghostWord = ghost(dayWord), marquee = homeMarquee(marqueeText),
            arrowPointsBack = false, arrowLabel = "all apps", showModeDots = true,
            sporty = sportyHome,
        )
    }
}

/** Your scrolling text as home shows it: on one line, lowercase like everything else. Blank = none. */
fun homeMarquee(text: String): String? =
    text.replace(Whitespace, " ").trim().lowercase().takeIf { it.isNotEmpty() }

/** Compiled once: this runs on every recomposition of the app's root. */
private val Whitespace = Regex("\\s+")
