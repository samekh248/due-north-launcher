package app.duenorth.launcher.feature.settings

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.feature.music.stateText
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.formatLongDuration
import app.duenorth.launcher.data.music.library.songCount
import app.duenorth.launcher.data.music.plex.PlexServer
import app.duenorth.launcher.data.music.plex.PlexState
import app.duenorth.launcher.data.settings.LauncherSettings
import java.text.NumberFormat
import kotlinx.coroutines.launch

/**
 * What settings › music shows besides switches: a summary of your library,
 * how much play history and saved online data there is, and the buttons to
 * clear them. Built from the music repositories (not LauncherSettings).
 */
data class MusicOptions(
    /** "1,204 songs · 96 albums · 3 h 12 min", or null while loading / no library. */
    val library: String? = null,
    /** How many songs the play history remembers. */
    val historySongs: Int = 0,
    /** "4.2 mb" of saved covers and lyrics, or null when there's none. */
    val savedOnline: String? = null,
    val onClearHistory: () -> Unit = {},
    val onClearSavedOnline: () -> Unit = {},
    val plex: PlexState = PlexState.SignedOut,
    /** "1.2 gb" of Plex songs saved for offline, or null when there's none. */
    val downloads: String? = null,
    val onPlexSignIn: () -> Unit = {},
    val onPlexCancel: () -> Unit = {},
    val onPlexSync: () -> Unit = {},
    val onPlexServer: (PlexServer) -> Unit = {},
    val onPlexLibrary: (key: String, show: Boolean) -> Unit = { _, _ -> },
    val onPlexSignOut: () -> Unit = {},
    val onRemoveDownloads: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    /** "downloading · 4,674 left", or null when nothing is queued. */
    val activeDownloads: String? = null,
    val onOpenActiveDownloads: () -> Unit = {},
)

@Composable
fun rememberMusicOptions(onOpenDownloads: () -> Unit = {}, onOpenActiveDownloads: () -> Unit = {}): MusicOptions {
    val container = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val libraryState by container.musicLibrary.state.collectAsStateWithLifecycle()
    val plays by container.playHistory.plays.collectAsStateWithLifecycle()
    // Bumped after "remove saved art and lyrics", so the size is measured again.
    var cleared by remember { mutableIntStateOf(0) }
    val savedBytes by produceState(0L, cleared) {
        value = container.onlineArtwork.sizeBytes() + container.lyrics.sizeBytes()
    }
    val plex by container.plex.state.collectAsStateWithLifecycle()
    val downloaded by container.plexDownloads.downloaded.collectAsStateWithLifecycle()
    val downloadBytes by produceState(0L, downloaded.size) { value = container.plexDownloads.sizeBytes() }
    val pending by container.plexDownloads.pending.collectAsStateWithLifecycle()
    val failed by container.plexDownloads.failed.collectAsStateWithLifecycle()
    val queueState by container.plexDownloads.state.collectAsStateWithLifecycle()
    val wifiOnly by container.plexDownloads.wifiOnly.collectAsStateWithLifecycle()

    val library = (libraryState as? LibraryState.Ready)?.library?.takeIf { !it.isEmpty }?.let { lib ->
        val count = NumberFormat.getIntegerInstance().format(lib.songs.size)
        val songs = if (lib.songs.size == 1) "1 song" else "$count songs"
        "$songs · ${if (lib.albums.size == 1) "1 album" else "${lib.albums.size} albums"} · ${formatLongDuration(lib.totalDurationMs)}"
    }
    return MusicOptions(
        library = library,
        historySongs = plays.size,
        savedOnline = savedBytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it).lowercase() },
        onClearHistory = container.playHistory::clear,
        onClearSavedOnline = {
            scope.launch {
                container.onlineArtwork.clear()
                container.lyrics.clear()
                container.artwork.clearMemory()
                cleared++
            }
        },
        plex = plex,
        downloads = downloadBytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it).lowercase() },
        onPlexSignIn = { container.plex.signIn(context) },
        onPlexCancel = container.plex::cancelSignIn,
        onPlexSync = container.plex::sync,
        onPlexServer = container.plex::chooseServer,
        onPlexLibrary = container.plex::showLibrary,
        onPlexSignOut = {
            container.plex.signOut()
            scope.launch {
                container.plexDownloads.removeAll()
                container.plexArtwork.clear()
            }
        },
        onRemoveDownloads = { scope.launch { container.plexDownloads.removeAll() } },
        onOpenDownloads = onOpenDownloads,
        activeDownloads = if (pending.isEmpty() && failed.isEmpty()) null else listOfNotNull(
            stateText(queueState, wifiOnly),
            pending.size.takeIf { it > 0 }?.let { "${NumberFormat.getIntegerInstance().format(it)} left" },
            failed.size.takeIf { it > 0 }?.let { "$it couldn't download" },
        ).joinToString(" · "),
        onOpenActiveDownloads = onOpenActiveDownloads,
    )
}

/**
 * settings › music › plex:
 *
 *   signed out   sign in to plex          stream and download from your server
 *   signing in   finish signing in        approve in the browser tab · tap to cancel
 *   signed in    plex · basement nas      4,210 songs · synced 5 min ago · tap to sync
 *                plex server              basement nas  dads server      (2+ servers)
 *                music · audiobooks       one switch per library            (2+ libraries)
 *                sign out of plex
 *
 * (Plex offline mode and downloads live at the top of settings › music, under OFFLINE.)
 */
private fun plexItems(
    s: LauncherSettings,
    music: MusicOptions,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
): List<SettingItem> = when (val p = music.plex) {
    PlexState.SignedOut -> listOf(
        SettingItem.Action(
            "plex", "sign in to plex",
            "stream and download from your plex server. you sign in on plex.tv in a browser tab",
            music.onPlexSignIn, extraSearch = "server stream login account",
        ),
    )
    PlexState.SigningIn -> listOf(
        SettingItem.Action("plex", "finish signing in to plex", "approve due north in the browser tab · tap to cancel", music.onPlexCancel),
    )
    is PlexState.SignedIn -> listOfNotNull(
        SettingItem.Action(
            "plex",
            "plex · ${p.server?.name?.lowercase() ?: "no server yet"}",
            when {
                s.plexOffline -> "offline mode · showing only downloaded songs"
                p.syncing -> "reading your server…"
                p.problem != null -> "${p.problem} · tap to try again"
                p.server == null -> "no plex server found on your account"
                else -> listOfNotNull(
                    if (p.songCount == 1) "1 song" else "${NumberFormat.getIntegerInstance().format(p.songCount)} songs",
                    p.syncedAtSec.takeIf { it > 0 }?.let {
                        "synced " + DateUtils.getRelativeTimeSpanString(it * 1000, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().lowercase()
                    },
                    "tap to sync",
                ).joinToString(" · ")
            },
            music.onPlexSync,
            extraSearch = "server sync refresh",
        ),
        p.servers.takeIf { it.size > 1 }?.let { servers ->
            SettingItem.Choice(
                key = "plex_server",
                title = "plex server",
                options = servers.map { server ->
                    SettingItem.Choice.Option(server.name.lowercase(), server.id == p.server?.id) { music.onPlexServer(server) }
                },
            )
        },
    ) + p.libraries.takeIf { it.size > 1 }.orEmpty().map { library ->
        val shown = library.key !in p.hiddenLibraries
        val lastOne = shown && p.libraries.count { it.key !in p.hiddenLibraries } == 1
        SettingItem.Toggle(
            "plex_library_${library.key}",
            "library · ${library.name.lowercase()}",
            when {
                lastOne -> "your only library switched on. turn another on first"
                shown -> "its songs, albums and playlists show in music"
                else -> "hidden from music. downloads from it stay saved"
            },
            shown, extraSearch = "plex library section audiobooks",
        ) { music.onPlexLibrary(library.key, !shown) }
    } + listOf(
        SettingItem.Action("plex_sign_out", "sign out of plex", "takes plex songs and downloads off the phone", music.onPlexSignOut, extraSearch = "log out"),
    )
}

/**
 * settings › music › OFFLINE, the first thing in music:
 *
 *   signed in to plex   offline mode        ( ●)   only downloaded songs show and play
 *                       manage downloads     ▸     1.2 gb saved for offline
 *                       active downloads     ▸     downloading · 4,674 left
 *                       download space             12 gb used of 32 gb
 *                       no limit  8 gb  16 gb  32 gb  64 gb  128 gb  256 gb
 *   no plex             works offline       (●)    locked: songs on the phone never need internet
 */
private fun offlineItems(
    s: LauncherSettings,
    music: MusicOptions,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
): List<SettingItem> = listOf(SettingItem.Label("music_offline_label", "offline")) +
    if (music.plex is PlexState.SignedIn) {
        listOf(
            SettingItem.Toggle(
                "plex_offline", "offline mode",
                if (s.plexOffline) "only downloaded songs show and play. nothing streams or syncs"
                else "switch on for planes and bad signal: only downloaded songs show and play",
                s.plexOffline, extraSearch = "plex airplane no connection downloads",
            ) { update { it.copy(plexOffline = !it.plexOffline) } },
            SettingItem.Action(
                "plex_downloads", "manage downloads",
                music.downloads?.let { "$it saved for offline · see, play or remove them" } ?: "nothing saved yet",
                music.onOpenDownloads, extraSearch = "offline storage remove",
            ),
            // The download queue, from anywhere in music: pause, reorder, cancel, wi-fi only.
            SettingItem.Action(
                "plex_active_downloads", "active downloads",
                music.activeDownloads ?: "nothing downloading",
                music.onOpenActiveDownloads, extraSearch = "download queue pause cancel wifi progress",
            ),
            // How much of the phone downloads may fill. At the limit, the queue pauses.
            SettingItem.Choice(
                key = "plex_download_limit",
                title = "download space",
                sub = listOf(
                    (music.downloads ?: "nothing") + " used" + if (s.downloadLimitGb > 0) " of ${s.downloadLimitGb} gb" else "",
                    if (s.downloadLimitGb > 0) "downloads pause at the limit" else "downloads always leave 2 gb free",
                ).joinToString(" · "),
                options = DOWNLOAD_LIMITS_GB.map { gb ->
                    SettingItem.Choice.Option(if (gb == 0) "no limit" else "$gb gb", s.downloadLimitGb == gb) {
                        update { it.copy(downloadLimitGb = gb) }
                    }
                },
            ),
        )
    } else {
        listOf(
            SettingItem.Locked(
                "music_offline", "works offline",
                "songs on your phone always play without internet. sign in to plex below to download more",
                extraSearch = "offline mode airplane",
            ),
        )
    }

/** settings › music. */
internal fun musicItems(s: LauncherSettings, music: MusicOptions, update: ((LauncherSettings) -> LauncherSettings) -> Unit): List<SettingItem> {
    fun toggle(key: String, title: String, sub: String, on: Boolean, extraSearch: String = "", flip: (LauncherSettings) -> LauncherSettings) =
        SettingItem.Toggle(key, title, sub, on, extraSearch) { update(flip) }
    return offlineItems(s, music, update) + listOfNotNull(
        SettingItem.Label("music_library_label", "library"),
        music.library?.let { SettingItem.Info("music_library", "your library", it) },
        toggle("music_on_home", "now playing on home", "song and play state under music", s.musicOnHome) {
            it.copy(musicOnHome = !it.musicOnHome)
        },
        SettingItem.Action(
            "clear_history", "clear play history",
            if (music.historySongs == 0) "nothing played yet" else "${songCount(music.historySongs)} remembered · resets most played and played lately",
            music.onClearHistory,
            extraSearch = "recently played most played forget",
        ),
    ) + listOf(SettingItem.Label("plex_label", "plex")) + plexItems(s, music, update) + listOfNotNull(
        SettingItem.Label("music_online_label", "online look-ups"),
        toggle(
            "online_album_art", "find missing album art",
            "for albums without a cover. sends album and artist names to musicbrainz and cover art archive",
            s.onlineAlbumArt, extraSearch = "internet online covers",
        ) { it.copy(onlineAlbumArt = !it.onlineAlbumArt) },
        toggle(
            "online_lyrics", "synced lyrics",
            "sends song, artist and album names to lrclib. lyrics on in now playing",
            s.onlineLyrics, extraSearch = "internet online words",
        ) { it.copy(onlineLyrics = !it.onlineLyrics) },
        music.savedOnline?.let {
            SettingItem.Action(
                "clear_saved_online", "remove saved art and lyrics",
                "$it kept for offline. found again when needed",
                music.onClearSavedOnline,
                extraSearch = "cache storage",
            )
        },
    )
}

/** The choices for settings › music › download space, in gigabytes (0 = no limit). */
private val DOWNLOAD_LIMITS_GB = listOf(0, 8, 16, 32, 64, 128, 256)
