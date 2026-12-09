package app.duenorth.launcher.data.music.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import app.duenorth.launcher.AppContainer
import app.duenorth.launcher.data.music.artwork.ArtworkLoader
import app.duenorth.launcher.data.music.artwork.ArtworkProvider
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.PlayHistory
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.songCount
import app.duenorth.launcher.data.music.plex.PlexPlaylist
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What Android Auto (and other "browse" apps, like a watch) see of the
 * library, and how they start music. Our own screens don't use the browse
 * part; they talk to the player directly through MusicPlayer.
 *
 *   root
 *   ├─ recent      shuffle everything, then what you played lately
 *   ├─ albums      every album ─▶ its songs
 *   ├─ artists     every artist ─▶ their songs
 *   └─ playlists   most played, recently played, yours ─▶ their songs
 *
 * Auto shows the four as tabs along the top. Ids say where an item lives,
 * so tapping a song can queue the rest of its album or playlist:
 *
 *   "album:<id>"             a folder
 *   "album:<id>|<song id>"   a song, inside that folder
 *
 * Voice ("play harbor & pine on due north") arrives as a search, handled by
 * [onSetMediaItems].
 */
@OptIn(UnstableApi::class) // onSetMediaItems is marked "unstable" (its API may still change)
internal class LibraryCallback(
    private val context: Context,
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val ownPackage: String,
    /** Turns a song id into a playable address (see PlaybackService.playableUri). */
    private val resolve: (MediaItem) -> Uri?,
) : MediaLibrarySession.Callback {

    // ── Browsing ────────────────────────────────────────────────────────────

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        immediate(LibraryResult.ofItem(folder(ROOT, "due north", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED), params))

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = future {
        val library = library()
        val song = library.song(mediaId.substringAfter(SEP))
        if (song != null) LibraryResult.ofItem(playable(mediaId.substringBefore(SEP), song).grantedTo(browser), null)
        else LibraryResult.ofError<MediaItem>(SessionError.ERROR_BAD_VALUE)
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
        val library = library()
        val children: List<MediaItem> = when {
            parentId == ROOT -> listOf(
                folder(RECENT, "recent", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                folder(ALBUMS, "albums", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                folder(ARTISTS, "artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                folder(PLAYLISTS, "playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
            )
            parentId == RECENT -> buildList {
                if (!library.isEmpty) add(shuffleAll(library))
                songsIn(RECENT, library).forEach { add(playable(RECENT, it)) }
            }
            parentId == ALBUMS -> library.albums.map { folder(ALBUM + it.id, it.title, MediaMetadata.MEDIA_TYPE_ALBUM, subtitle = it.artist, artworkKey = it.artworkKey) }
            parentId == ARTISTS -> library.artists.map {
                folder(ARTIST + it.name, it.name, MediaMetadata.MEDIA_TYPE_ARTIST, subtitle = songCount(it.songs.size), artworkKey = it.albums.firstOrNull()?.artworkKey)
            }
            parentId == PLAYLISTS -> buildList {
                if (container.playHistory.plays.value.isNotEmpty()) {
                    add(folder(PLAYLIST + AUTO_MOST, "most played", MediaMetadata.MEDIA_TYPE_PLAYLIST))
                    add(folder(PLAYLIST + AUTO_RECENT, "recently played", MediaMetadata.MEDIA_TYPE_PLAYLIST))
                }
                container.playlists.playlists.value.forEach { add(folder(PLAYLIST + it.id, it.name, MediaMetadata.MEDIA_TYPE_PLAYLIST, subtitle = songCount(it.songIds.size))) }
                // Your Plex server's playlists (made in Plexamp or Plex).
                container.plex.playlists.value.forEach { add(folder(PLAYLIST + it.id, it.name, MediaMetadata.MEDIA_TYPE_PLAYLIST, subtitle = "plex · ${songCount(it.songIds.size)}")) }
            }
            else -> songsIn(parentId, library).map { playable(parentId, it) }
        }
        LibraryResult.ofItemList(children.page(page, pageSize).onEach { it.grantedTo(browser) }, params)
    }

    // ── Searching (the search button in Auto) ───────────────────────────────

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> = future {
        session.notifySearchResultChanged(browser, query, search(query, library()).size, params)
        LibraryResult.ofVoid()
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
        LibraryResult.ofItemList(search(query, library()).map { playable(SEARCH, it) }.page(page, pageSize).onEach { it.grantedTo(browser) }, params)
    }

    // ── Playing ─────────────────────────────────────────────────────────────

    /**
     * "Play this": a tapped song (play its whole folder from there), a voice
     * search, or a full queue from our own screens.
     */
    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = future {
        val single = mediaItems.singleOrNull()
        val query = single?.requestMetadata?.searchQuery
        val (songs, start) = when {
            // Voice: "play <something> on due north". Empty query = "play some music".
            single != null && single.mediaId.isEmpty() && query != null -> {
                val library = library()
                (if (query.isBlank()) library.songs.shuffled() else search(query, library)) to 0
            }
            // A song tapped in Auto: queue its folder, starting at it.
            single != null && SEP in single.mediaId && controller.packageName != ownPackage -> {
                val parent = single.mediaId.substringBefore(SEP)
                val songId = single.mediaId.substringAfter(SEP)
                val library = library()
                val list = if (parent == SHUFFLE) library.songs.shuffled() else songsIn(parent, library).ifEmpty { listOfNotNull(library.song(songId)) }
                list to list.indexOfFirst { it.id == songId }.coerceAtLeast(0)
            }
            else -> null to startIndex
        }
        if (songs != null) {
            MediaSession.MediaItemsWithStartPosition(playableItems(songs.map(::toMediaItem)), start, 0L)
        } else {
            val items = accepted(controller, mediaItems)
            val index = if (startIndex == C.INDEX_UNSET) startIndex else startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            MediaSession.MediaItemsWithStartPosition(items, index, startPositionMs)
        }
    }

    /** Adding to the queue ("play next", "add to queue"). */
    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> = future { accepted(controller, mediaItems) }

    /**
     * Due North's own screens may queue any song they hand us. Anything else
     * (Auto, a watch) may only queue songs that are in the library, looked up
     * by id, so no other app can make us open an arbitrary file or URL.
     */
    private suspend fun accepted(controller: MediaSession.ControllerInfo, items: List<MediaItem>): MutableList<MediaItem> {
        if (controller.packageName == ownPackage) return playableItems(items)
        val library = library()
        return playableItems(items.mapNotNull { item -> item.mediaId.substringAfter(SEP).let { id -> library.song(id) ?: container.plex.song(id) }?.let(::toMediaItem) })
    }

    /**
     * Gives each item the address to play it from, and a cover that other
     * apps can read.
     *
     * Our screens tag a cover with a private "duenorth-art:" URI that only
     * this app understands. Whatever is playing gets shown by Android Auto's
     * now-playing card too, which reads the cover URI straight from the
     * session and can't open that one: it showed a blank square. So the cover
     * is swapped for an ArtworkProvider content:// address, which the car
     * apps are allowed to read:
     *
     *   duenorth-art:album:42  ──▶  content://…artwork/art/album%3A42
     *                                 + read grant for Android Auto
     *
     * Our own screens and the notification still turn it back into a key
     * (ArtworkLoader.fromUri), so nothing changes for them. All of this is
     * local: covers come from the phone's own cache, so it works offline.
     */
    private fun playableItems(items: List<MediaItem>): MutableList<MediaItem> =
        items.mapNotNull { item ->
            resolve(item)?.let { item.buildUpon().setUri(it).setMediaMetadata(carReadable(item.mediaMetadata)).build() }
        }.toMutableList()

    /** [metadata] with its cover swapped for a granted ArtworkProvider address (unchanged if it has none). */
    private fun carReadable(metadata: MediaMetadata): MediaMetadata {
        val key = metadata.artworkUri?.let(ArtworkLoader::fromUri) ?: return metadata
        val uri = ArtworkProvider.uriFor(context, key) ?: return metadata
        ArtworkProvider.grantToCars(context, uri)
        return metadata.buildUpon().setArtworkUri(uri).build()
    }

    // ── Bits ────────────────────────────────────────────────────────────────

    /** The library as it is now; waits (briefly) for the first read after a cold start. */
    private suspend fun library(): MusicLibrary {
        val state = withTimeoutOrNull(LIBRARY_WAIT_MS) { container.musicLibrary.state.first { it !is LibraryState.Loading } }
        return (state as? LibraryState.Ready)?.library ?: MusicLibrary.Empty
    }

    private fun songsIn(parent: String, library: MusicLibrary): List<Song> {
        val plays = container.playHistory.plays.value
        return when {
            parent == RECENT -> PlayHistory.recentlyPlayed(plays, library).ifEmpty { library.songs.sortedByDescending { it.addedAtSec }.take(PlayHistory.AUTO_LIMIT) }
            parent.startsWith(ALBUM) -> library.album(parent.removePrefix(ALBUM))?.songs.orEmpty()
            parent.startsWith(ARTIST) -> library.artist(parent.removePrefix(ARTIST))?.songs.orEmpty()
            parent == PLAYLIST + AUTO_MOST -> PlayHistory.mostPlayed(plays, library)
            parent == PLAYLIST + AUTO_RECENT -> PlayHistory.recentlyPlayed(plays, library)
            parent.startsWith(PLAYLIST + PlexPlaylist.ID_PREFIX) ->
                container.plex.playlist(parent.removePrefix(PLAYLIST))?.let { container.plex.playlistSongs(it, library) }.orEmpty()
            parent.startsWith(PLAYLIST) -> container.playlists.playlist(parent.removePrefix(PLAYLIST))?.songs(library).orEmpty()
            else -> emptyList()
        }
    }

    private fun search(query: String, library: MusicLibrary): List<Song> = library.search(query, SEARCH_LIMIT)

    /**
     * Covers: Auto reads them from ArtworkProvider (content:// addresses), and
     * only after we grant the browsing app read access to each one.
     */
    private fun MediaItem.grantedTo(browser: MediaSession.ControllerInfo): MediaItem {
        val uri = mediaMetadata.artworkUri ?: return this
        if (browser.packageName != ownPackage) runCatching { ArtworkProvider.grant(context, browser.packageName, uri) }
        return this
    }

    private fun folder(id: String, title: String, type: Int, subtitle: String? = null, artworkKey: String? = null) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title.lowercase())
                .setSubtitle(subtitle?.lowercase())
                .setArtworkUri(artworkKey?.let { ArtworkProvider.uriFor(context, it) })
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(type)
                .build(),
        )
        .build()

    private fun playable(parent: String, song: Song) = MediaItem.Builder()
        .setMediaId(parent + SEP + song.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(song.title.lowercase())
                .setArtist(song.artist.lowercase())
                .setAlbumTitle(song.album.lowercase())
                .setArtworkUri(ArtworkProvider.uriFor(context, song.artworkKey))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build(),
        )
        .build()

    private fun shuffleAll(library: MusicLibrary) = MediaItem.Builder()
        .setMediaId(SHUFFLE + SEP + (library.songs.firstOrNull()?.id ?: ""))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("shuffle everything")
                .setSubtitle(songCount(library.songs.size))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                .build(),
        )
        .build()

    private fun <T> List<T>.page(page: Int, pageSize: Int): ImmutableList<T> {
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return ImmutableList.copyOf(this)
        return ImmutableList.copyOf(drop(page * pageSize).take(pageSize))
    }

    /** Runs [block] on the service's scope and hands Media3 a future for its answer. */
    private fun <T : Any> future(block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        scope.launch {
            try {
                result.set(block())
            } catch (e: Throwable) {
                result.setException(e)
            }
        }
        return result
    }

    private fun <T : Any> immediate(value: T): ListenableFuture<T> = SettableFuture.create<T>().apply { set(value) }

    private companion object {
        const val ROOT = "root"
        const val RECENT = "recent"
        const val ALBUMS = "albums"
        const val ARTISTS = "artists"
        const val PLAYLISTS = "playlists"
        const val SEARCH = "search"
        const val SHUFFLE = "shuffle"
        const val ALBUM = "album:"
        const val ARTIST = "artist:"
        const val PLAYLIST = "playlist:"
        const val AUTO_MOST = "auto:most"
        const val AUTO_RECENT = "auto:recent"
        const val SEP = '|'
        const val LIBRARY_WAIT_MS = 5_000L
        const val SEARCH_LIMIT = 100
    }
}
