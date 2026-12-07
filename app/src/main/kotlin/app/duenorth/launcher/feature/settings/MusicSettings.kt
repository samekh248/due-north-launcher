package app.duenorth.launcher.feature.settings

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
import app.duenorth.launcher.data.music.LibraryState
import app.duenorth.launcher.data.music.formatLongDuration
import app.duenorth.launcher.data.music.songCount
import app.duenorth.launcher.data.settings.LauncherSettings
import kotlinx.coroutines.launch
import java.text.NumberFormat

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
)

@Composable
fun rememberMusicOptions(): MusicOptions {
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
    )
}

/** settings › music. */
internal fun musicItems(s: LauncherSettings, music: MusicOptions, update: ((LauncherSettings) -> LauncherSettings) -> Unit): List<SettingItem> {
    fun toggle(key: String, title: String, sub: String, on: Boolean, extraSearch: String = "", flip: (LauncherSettings) -> LauncherSettings) =
        SettingItem.Toggle(key, title, sub, on, extraSearch) { update(flip) }
    return listOfNotNull(
        music.library?.let { SettingItem.Info("music_library", "your library", it) },
        toggle("music_on_home", "now playing on home", "song and play state under music", s.musicOnHome) {
            it.copy(musicOnHome = !it.musicOnHome)
        },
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
        SettingItem.Action(
            "clear_history", "clear play history",
            if (music.historySongs == 0) "nothing played yet" else "${songCount(music.historySongs)} remembered · resets most played and played lately",
            music.onClearHistory,
            extraSearch = "recently played most played forget",
        ),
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
