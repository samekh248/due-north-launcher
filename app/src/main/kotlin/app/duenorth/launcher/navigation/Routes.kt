package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey
import app.duenorth.launcher.feature.settings.SettingsCategory
import kotlinx.serialization.Serializable

/*
 * Every place you can be in the app, as a type. Navigation 3 keeps a plain
 * list of these (the "back stack"); the last one is what's on screen.
 *
 *   home ──(→)─────────────▶ all apps (A–Z, search at the top)
 *    │  ──(music row)─────▶ music hub ──▶ album / artist
 *    │                         └─(mini player)──▶ now playing ──▶ up next
 *    │  ──(music row, while playing)──▶ now playing, with the hub under it for Back
 *    └──(settings row)────▶ settings (search at the top) ──▶ settings category
 *
 * A music mode (settings › modes) puts the music hub where home is:
 *
 *   music hub ──(→)──▶ all apps
 *       └──(⚙ beside the arrow)──▶ settings ──▶ settings category
 *
 * @Serializable lets the back stack survive the process being killed in the
 * background (Android does this to save memory) and be restored exactly.
 */

@Serializable
data object HomeRoute : NavKey

@Serializable
data class AllAppsRoute(
    /** Open with the keyboard up, ready to type (kept for a future search gesture). */
    val focusSearch: Boolean = false,
    /** Opened from an empty quick access spot: tapping an app adds it there instead of opening it. */
    val pickForQuickAccess: Boolean = false,
) : NavKey

@Serializable
data object NowPlayingRoute : NavKey

/** The music hub (recent · artists · albums · songs). */
@Serializable
data object MusicRoute : NavKey

/**
 * One album. The title and artist ride along so the shell can show the
 * artist as the ghost word before the library has even loaded.
 */
@Serializable
data class AlbumRoute(val albumId: String, val title: String, val artist: String) : NavKey

@Serializable
data class ArtistRoute(val name: String) : NavKey

/**
 * One playlist: one you made (its id), or an automatic one ("auto:most",
 * "auto:recent"). The name rides along for the ghost word.
 */
@Serializable
data class PlaylistRoute(val id: String, val name: String) : NavKey

/** Plex songs saved on the phone, and offline mode. */
@Serializable
data object DownloadsRoute : NavKey

/** The downloads manager: what's downloading now, up next, and what couldn't. */
@Serializable
data object ActiveDownloadsRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data class SettingsCategoryRoute(val category: SettingsCategory) : NavKey
