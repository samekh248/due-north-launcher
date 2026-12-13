package app.duenorth.launcher.data.music.library

import androidx.compose.runtime.Immutable
import app.duenorth.launcher.data.apps.QuickAccessList
import app.duenorth.launcher.data.apps.QuickAccessRepository
import app.duenorth.launcher.data.music.plex.PlexPlaylist
import app.duenorth.launcher.data.settings.SavedList
import app.duenorth.launcher.data.settings.SettingsRepository
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/*
 * Quick access in a music mode: hold the arrow on the music hub and your
 * albums, artists, playlists and songs bloom out round it, with settings last.
 * (On the normal home screen, quick access is apps: QuickAccessRepository.)
 *
 *   settings.musicShortcuts ─┐
 *   your library ────────────┤
 *   your playlists (+ plex) ─┼──▶ shortcuts (StateFlow, in order)
 *   what you played lately ──┘
 *
 * Until you pick, it offers the albums you played lately (or, before you've
 * played anything, the newest albums). The first time you add or remove one,
 * that list is written down as your own, the same way app quick access works.
 */

/** What kind of thing a music shortcut opens. [word] is the key's prefix. */
enum class MusicShortcutKind(val word: String) { Album("album"), Artist("artist"), Playlist("playlist"), Song("song") }

/**
 * A saved pointer to an album, artist, playlist or song. Saved as
 * "album:<id>", with the id URL-encoded: album ids, artist names and song
 * titles can hold commas (the saved list's separator) and other odd characters.
 */
@Immutable
data class MusicShortcutRef(val kind: MusicShortcutKind, val id: String) {
    val key: String get() = kind.word + ":" + URLEncoder.encode(id, Charsets.UTF_8)

    companion object {
        /** Reads [key] back. Null for anything that isn't one of ours. */
        fun parse(key: String): MusicShortcutRef? {
            val word = key.substringBefore(':', missingDelimiterValue = "")
            val rest = key.substringAfter(':', missingDelimiterValue = "")
            val kind = MusicShortcutKind.entries.firstOrNull { it.word == word } ?: return null
            if (rest.isEmpty()) return null
            return runCatching { MusicShortcutRef(kind, URLDecoder.decode(rest, Charsets.UTF_8)) }.getOrNull()
        }

        fun album(album: Album) = MusicShortcutRef(MusicShortcutKind.Album, album.id)
        fun artist(name: String) = MusicShortcutRef(MusicShortcutKind.Artist, name)
        fun playlist(id: String) = MusicShortcutRef(MusicShortcutKind.Playlist, id)
        fun song(song: Song) = MusicShortcutRef(MusicShortcutKind.Song, song.id)
    }
}

/** One bubble, found in the library: what it shows and what it opens. */
@Immutable
sealed interface MusicShortcut {
    val ref: MusicShortcutRef
    val label: String

    /** The cover to show in the bubble, or null (a playlist shows its line icon). */
    val artworkKey: String?

    data class AlbumItem(val album: Album) : MusicShortcut {
        override val ref get() = MusicShortcutRef.album(album)
        override val label get() = album.title.lowercase()
        override val artworkKey get() = album.artworkKey
    }

    data class ArtistItem(val artist: Artist) : MusicShortcut {
        override val ref get() = MusicShortcutRef.artist(artist.name)
        override val label get() = artist.name.lowercase()
        override val artworkKey get() = artist.albums.firstOrNull()?.artworkKey
    }

    data class PlaylistItem(val id: String, val name: String) : MusicShortcut {
        override val ref get() = MusicShortcutRef.playlist(id)
        override val label get() = name.lowercase()
        override val artworkKey: String? get() = null
    }

    data class SongItem(val song: Song) : MusicShortcut {
        override val ref get() = MusicShortcutRef.song(song)
        override val label get() = song.title.lowercase()
        override val artworkKey get() = song.artworkKey
    }
}

class MusicQuickAccess(
    private val settings: SettingsRepository,
    library: StateFlow<LibraryState>,
    plays: StateFlow<Map<String, PlayRecord>>,
    playlists: StateFlow<List<Playlist>>,
    plexPlaylists: StateFlow<List<PlexPlaylist>>,
    appScope: CoroutineScope,
) {
    /** What's in music quick access right now, in order (slot 1 first). */
    val shortcuts: StateFlow<List<MusicShortcut>> =
        combine(settings.settings, library, plays, playlists, plexPlaylists) { s, state, played, mine, plex ->
            val lib = (state as? LibraryState.Ready)?.library ?: return@combine emptyList()
            resolve(s?.musicShortcuts.orEmpty(), lib, played, mine, plex)
        }
            // Only while something shows it (the music hub's arrow, in a music mode), so
            // the library isn't kept loaded for nothing on the normal home screen.
            .stateIn(appScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun contains(ref: MusicShortcutRef): Boolean = shortcuts.value.any { it.ref == ref }

    val isFull: Boolean get() = shortcuts.value.size >= MAX

    fun add(ref: MusicShortcutRef) = settings.update { s ->
        s.editMode { it.copy(musicShortcuts = QuickAccessList.add(written(it.musicShortcuts), ref.key, MAX)) }
    }

    fun remove(ref: MusicShortcutRef) = settings.update { s ->
        s.editMode { it.copy(musicShortcuts = QuickAccessList.remove(written(it.musicShortcuts), ref.key)) }
    }

    /** One place earlier round the arrow (towards slot 1). */
    fun moveEarlier(ref: MusicShortcutRef) = settings.update { s ->
        s.editMode { it.copy(musicShortcuts = SavedList.moveUp(written(it.musicShortcuts), ref.key)) }
    }

    /** What's showing, written down as yours (same rules as app quick access). */
    private fun written(saved: List<String>): List<String> {
        val showing = shortcuts.value.map { it.ref.key }
        return QuickAccessList.editable(saved = saved, defaults = showing, installed = showing.toSet(), max = MAX)
    }

    companion object {
        /** Same room as app quick access: the arc's last bubble is always settings. */
        const val MAX = QuickAccessRepository.MAX

        /**
         * Your picks in order (ones that are gone, like a deleted playlist, drop
         * out), or the albums you played lately if you've never picked.
         */
        fun resolve(
            saved: List<String>,
            library: MusicLibrary,
            plays: Map<String, PlayRecord>,
            playlists: List<Playlist>,
            plexPlaylists: List<PlexPlaylist>,
        ): List<MusicShortcut> {
            if (saved.isEmpty()) {
                // Automatic picks stop at five; the rest of the honeycomb is for ones you add.
                val auto = QuickAccessRepository.AUTO_PICKS
                val lately = PlayHistory.albumsPlayedLately(plays, library, limit = auto)
                return lately.ifEmpty { library.recentlyAdded.take(auto) }.map { MusicShortcut.AlbumItem(it) }
            }
            return saved.mapNotNull { key ->
                val ref = MusicShortcutRef.parse(key) ?: return@mapNotNull null
                when (ref.kind) {
                    MusicShortcutKind.Album -> library.album(ref.id)?.let { MusicShortcut.AlbumItem(it) }
                    MusicShortcutKind.Artist -> library.artist(ref.id)?.let { MusicShortcut.ArtistItem(it) }
                    MusicShortcutKind.Song -> library.song(ref.id)?.let { MusicShortcut.SongItem(it) }
                    MusicShortcutKind.Playlist -> playlistName(ref.id, playlists, plexPlaylists)?.let { MusicShortcut.PlaylistItem(ref.id, it) }
                }
            }.distinctBy { it.ref }.take(MAX)
        }

        private fun playlistName(id: String, playlists: List<Playlist>, plexPlaylists: List<PlexPlaylist>): String? = when {
            id == RECENTLY_PLAYED_ID -> "recently played"
            id.startsWith(PlexPlaylist.ID_PREFIX) -> plexPlaylists.firstOrNull { it.id == id }?.name
            else -> playlists.firstOrNull { it.id == id }?.name
        }

        /** The automatic "recently played" playlist (feature/music/PlaylistScreens.kt). */
        const val RECENTLY_PLAYED_ID = "auto:recent"
    }
}
