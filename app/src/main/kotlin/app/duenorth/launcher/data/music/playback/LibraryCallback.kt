package app.duenorth.launcher.data.music.playback

import android.content.Context
import android.os.Bundle
import android.net.Uri
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.duenorth.launcher.AppContainer
import app.duenorth.launcher.data.music.artwork.ArtworkLoader
import app.duenorth.launcher.data.music.artwork.ArtworkProvider
import app.duenorth.launcher.data.music.library.Album
import app.duenorth.launcher.data.music.library.Artist
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.PlayHistory
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.albumCount
import app.duenorth.launcher.data.music.library.albumDetailFor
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
 *   ├─ artists     every artist ─▶ their albums ─▶ songs
 *   └─ playlists   most played, recently played, yours ─▶ their songs
 *
 * Auto shows the four as tabs along the top. Albums and artists show as a
 * grid of covers; songs and playlists as lists. Every album, artist and
 * playlist starts with a "shuffle" row. Ids say where an item lives,
 * so tapping a song can queue the rest of its album or playlist:
 *
 *   "album:<id>"             a folder
 *   "album:<id>|<song id>"   a song, inside that folder
 *
 * Voice ("play harbor & pine on due north", "play my road trip playlist")
 * arrives as a search, handled by [onSetMediaItems]. A playlist's name plays
 * that playlist; anything else searches songs.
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

    // ── Connecting ──────────────────────────────────────────────────────────

    /**
     * Every app that connects (Auto, a watch, our own screens) may also send
     * the shuffle and repeat buttons' commands (see CarButtons).
     */
    override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
        val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
            .add(CarButtons.SHUFFLE)
            .add(CarButtons.REPEAT)
            .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailableSessionCommands(commands).build()
    }

    /** A shuffle or repeat button was tapped on now playing. */
    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> = immediate(
        if (CarButtons.handle(customCommand, session.player)) SessionResult(SessionResult.RESULT_SUCCESS)
        else SessionResult(SessionError.ERROR_NOT_SUPPORTED),
    )

    // ── Browsing ────────────────────────────────────────────────────────────

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        immediate(LibraryResult.ofItem(folder(ROOT, "due north", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED), rootParams()))

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = future {
        val library = library()
        val id = mediaId.substringAfter(SEP)
        val song = library.song(id) ?: container.plex.song(id)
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
            // The four tabs, each with a small line icon (res/drawable/auto_tab_*).
            parentId == ROOT -> listOf(
                folder(RECENT, "recent", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, icon = "auto_tab_recent"),
                folder(ALBUMS, "albums", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, childStyle = GRID, icon = "auto_tab_albums"),
                folder(ARTISTS, "artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS, childStyle = GRID, icon = "auto_tab_artists"),
                folder(PLAYLISTS, "playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, icon = "auto_tab_playlists"),
            )
            // Nothing to show (no music chosen yet, or no access): say what to do.
            library.isEmpty && parentId in TABS -> listOf(note("no music yet", "open due north on your phone to choose your music"))
            parentId == RECENT -> buildList {
                add(shuffleAll(library))
                songsIn(RECENT, library).forEach { add(playable(RECENT, it).inGroup(if (container.playHistory.plays.value.isEmpty()) "newest" else "played lately")) }
            }
            parentId == ALBUMS -> library.albums.map { albumFolder(it) }
            parentId == ARTISTS -> library.artists.map(::artistFolder)
            // An artist opens to their albums. "shuffle" above them plays everything they have.
            parentId.startsWith(ARTIST) -> library.artist(parentId.removePrefix(ARTIST))?.let { artist ->
                (if (artist.songs.size > 1) listOf(shuffleRow(parentId, artist.songs.size)) else emptyList()) +
                    artist.albums.map { albumFolder(it, albumDetailFor(artist, it)) }
            }.orEmpty()
            parentId == PLAYLISTS -> playlists(library).map { playlistFolder(it).inGroup(it.group) }
                .ifEmpty { listOf(note("no playlists yet", "make one on your phone: hold a song › add to playlist")) }
            else -> {
                val songs = songsIn(parentId, library)
                // A "shuffle" row first, when there's something to shuffle.
                (if (songs.size > 1) listOf(shuffleRow(parentId, songs.size)) else emptyList()) + songs.map { playable(parentId, it) }
            }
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
        session.notifySearchResultChanged(browser, query, searchResults(query, library()).size, params)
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
        LibraryResult.ofItemList(searchResults(query, library()).page(page, pageSize).onEach { it.grantedTo(browser) }, params)
    }

    /**
     * Search results in labelled groups, folders first so a whole album or
     * playlist is one tap away:
     *
     *   playlists   road trip
     *   albums      harbor & pine
     *   artists     harbor
     *   songs       …
     */
    private fun searchResults(query: String, library: MusicLibrary): List<MediaItem> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        fun matches(text: String) = text.lowercase().let { t -> words.all { it in t } }
        val playlists = playlists(library).filter { AutoQueue.matchPlaylist(query, listOf(it.name), loose = true) == 0 }
        val albums = library.albums.asSequence().filter { matches("${it.title} ${it.artist}") }.take(SEARCH_FOLDER_LIMIT).toList()
        val artists = library.artists.asSequence().filter { matches(it.name) }.take(SEARCH_FOLDER_LIMIT).toList()
        return playlists.map { playlistFolder(it).inGroup("playlists") } +
            albums.map { albumFolder(it).inGroup("albums") } +
            artists.map { artistFolder(it).inGroup("artists") } +
            search(query, library).map { playable(SEARCH, it).inGroup("songs") }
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
            single != null && single.mediaId.isEmpty() && query != null -> voice(query, single.requestMetadata.extras, library()) to 0
            // A song tapped in Auto: queue its folder (album, artist, playlist…), starting at it.
            single != null && SEP in single.mediaId && controller.packageName != ownPackage -> {
                val parent = single.mediaId.substringBefore(SEP)
                val songId = single.mediaId.substringAfter(SEP)
                val library = library()
                when {
                    parent == SHUFFLE -> library.songs.shuffled() to 0
                    // "shuffle" at the top of an album, artist or playlist:
                    // queue it in order with shuffle mode on, from a random
                    // song, so turning shuffle off returns to the real order.
                    parent.startsWith(SHUFFLE_IN) -> {
                        val list = songsIn(parent.removePrefix(SHUFFLE_IN), library)
                        mediaSession.player.shuffleModeEnabled = true
                        list to (if (list.isEmpty()) 0 else list.indices.random())
                    }
                    else -> {
                        val list = songsIn(parent, library).ifEmpty { listOfNotNull(library.song(songId) ?: container.plex.song(songId)) }
                        list to list.indexOfFirst { it.id == songId }.coerceAtLeast(0)
                    }
                }
            }
            else -> null to startIndex
        }
        if (songs != null) {
            // Some songs may not be playable right now (a Plex song offline,
            // with no download). They're left out, so the start position has
            // to be worked out again on what's left: the old index could point
            // at the wrong song, or past the end, and then nothing played.
            val candidates = songs.map(::toMediaItem)
            val (items, index) = AutoQueue.keepPlayable(candidates.map { it to resolve(it) }, start) { it.second != null }
            if (items.isEmpty()) tellNothingPlays(mediaSession, controller, found = songs.isNotEmpty())
            // Names the queue ("road trip", "harbor & pine"): Auto shows it above the queue list.
            mediaSession.player.playlistMetadata = MediaMetadata.Builder().setTitle(queueTitle(single, query, library())).build()
            MediaSession.MediaItemsWithStartPosition(items.mapNotNull { (item, uri) -> uri?.let { playableItem(item.lowercased(), it) } }.toMutableList(), index, 0L)
        } else {
            val items = accepted(controller, mediaItems)
            val index = if (startIndex == C.INDEX_UNSET) startIndex else startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            MediaSession.MediaItemsWithStartPosition(items, index, startPositionMs)
        }
    }

    /** What to call a queue started from Auto, from the folder it came from. */
    private fun queueTitle(single: MediaItem?, query: String?, library: MusicLibrary): String {
        if (single == null) return ""
        if (single.mediaId.isEmpty()) return query?.takeIf { it.isNotBlank() }?.lowercase() ?: "shuffle everything"
        val parent = single.mediaId.substringBefore(SEP).removePrefix(SHUFFLE_IN)
        return when {
            parent == SHUFFLE -> "shuffle everything"
            parent == RECENT -> "recent"
            parent == SEARCH -> "search"
            parent.startsWith(ARTIST) -> parent.removePrefix(ARTIST).lowercase()
            parent.startsWith(ALBUM) -> library.album(parent.removePrefix(ALBUM))?.title?.lowercase().orEmpty()
            parent.startsWith(PLAYLIST) -> playlists(library).firstOrNull { it.id == parent }?.name?.lowercase().orEmpty()
            else -> ""
        }
    }

    /**
     * What a voice request should play.
     *
     *   "play road trip"            a playlist called that? play it
     *   "play my road trip playlist" (the assistant also tags it as a playlist)
     *   "play harbor & pine"        otherwise, songs matching the words
     *
     * Before this, a playlist's name was only searched among song titles,
     * artists and albums, so asking for a playlist found nothing.
     */
    private fun voice(query: String, extras: android.os.Bundle?, library: MusicLibrary): List<Song> {
        val named = extras?.getString(MediaStore.EXTRA_MEDIA_PLAYLIST).orEmpty()
        val askedForPlaylist = named.isNotBlank() ||
            extras?.getString(MediaStore.EXTRA_MEDIA_FOCUS) == MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE
        if (query.isBlank() && named.isBlank()) return library.songs.shuffled()
        val playlists = playlists(library)
        val names = playlists.map { it.name }
        fun playlistSongs(i: Int) = playlists.getOrNull(i)?.let { songsIn(it.id, library) }.orEmpty()
        val spoken = named.ifBlank { query }
        val playlist = playlistSongs(AutoQueue.matchPlaylist(spoken, names, loose = askedForPlaylist))
        if (playlist.isNotEmpty()) return playlist
        val found = search(query, library)
        if (found.isNotEmpty()) return found
        // Nothing by that name in songs either: try part of a playlist's name.
        return playlistSongs(AutoQueue.matchPlaylist(spoken, names, loose = true))
    }

    /**
     * Nothing to play: say so on the car screen instead of sitting silent.
     * Sent as a non-fatal error, so the session stays usable for the next try.
     */
    private fun tellNothingPlays(session: MediaSession, controller: MediaSession.ControllerInfo, found: Boolean) {
        if (controller.packageName == ownPackage) return
        val message = if (found) "these songs need a connection to plex" else "couldn't find that in your music"
        runCatching { session.sendError(controller, SessionError(SessionError.ERROR_NOT_SUPPORTED, message)) }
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
        items.mapNotNull { item -> resolve(item)?.let { playableItem(item, it) } }.toMutableList()

    /**
     * Due North writes everything in lowercase, and the car's browse lists
     * already do. The car's now playing screen shows the queued song's own
     * tags, which kept their capitals ("Salt Air") until this.
     */
    private fun MediaItem.lowercased(): MediaItem = buildUpon().setMediaMetadata(
        mediaMetadata.buildUpon()
            .setTitle(mediaMetadata.title?.toString()?.lowercase())
            .setArtist(mediaMetadata.artist?.toString()?.lowercase())
            .setAlbumTitle(mediaMetadata.albumTitle?.toString()?.lowercase())
            .setAlbumArtist(mediaMetadata.albumArtist?.toString()?.lowercase())
            .build(),
    ).build()

    private fun playableItem(item: MediaItem, uri: Uri): MediaItem =
        item.buildUpon().setUri(uri).setMediaMetadata(carReadable(item.mediaMetadata)).build()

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

    /** A playlist as Auto sees it: its folder id ("playlist:…"), name and song count. */
    private class AutoPlaylist(val id: String, val name: String, val group: String, val subtitle: String? = null, val artworkKey: String? = null)

    /**
     * Every playlist Auto offers, in the order the playlists tab shows them.
     * Each borrows its first song's cover, so the list isn't blank squares.
     *
     * Counts are the songs that can play now. In Plex offline mode the library
     * holds only downloaded Plex songs, so a playlist with none of them on the
     * phone is left out, as on the phone's playlists pivot.
     */
    private fun playlists(library: MusicLibrary): List<AutoPlaylist> = buildList {
        val plays = container.playHistory.plays.value
        val offline = container.settingsRepository.settings.value?.plexOffline == true
        val played = PlayHistory.mostPlayed(plays, library)
        if (played.isNotEmpty()) {
            add(AutoPlaylist(PLAYLIST + AUTO_MOST, "most played", "made for you", artworkKey = played.first().artworkKey))
            add(AutoPlaylist(PLAYLIST + AUTO_RECENT, "recently played", "made for you", artworkKey = PlayHistory.recentlyPlayed(plays, library).firstOrNull()?.artworkKey))
        }
        container.playlists.playlists.value.forEach {
            val songs = it.songs(library)
            // Offline, keep one that was always empty (just made), drop one whose songs aren't here.
            if (offline && songs.isEmpty() && it.songIds.isNotEmpty()) return@forEach
            add(AutoPlaylist(PLAYLIST + it.id, it.name, "yours", songCount(songs.size), songs.firstOrNull()?.artworkKey))
        }
        // Your Plex server's playlists (made in Plexamp or Plex).
        container.plex.playlists.value.forEach {
            val songs = container.plex.playlistSongs(it, library)
            if (songs.isEmpty()) return@forEach
            add(AutoPlaylist(PLAYLIST + it.id, it.name, "from plex", songCount(songs.size), songs.first().artworkKey))
        }
    }

    private fun playlistFolder(p: AutoPlaylist) =
        folder(p.id, p.name, MediaMetadata.MEDIA_TYPE_PLAYLIST, subtitle = p.subtitle, artworkKey = p.artworkKey)

    /**
     * Tells Auto how to lay the library out: folders of folders as a grid
     * of covers, songs as a list. (Folders can override it; see [folder].)
     */
    private fun rootParams(): LibraryParams = LibraryParams.Builder()
        .setExtras(
            Bundle().apply {
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            },
        )
        .build()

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

    /** A folder Auto can open. [childStyle] = how its contents lay out (null: Auto's default, a list). */
    /**
     * [icon] is a drawable's name, for the tabs: Auto draws it from our
     * resources (an android.resource:// address, which needs no grant).
     */
    private fun folder(
        id: String,
        title: String,
        type: Int,
        subtitle: String? = null,
        artworkKey: String? = null,
        childStyle: Int? = null,
        icon: String? = null,
    ) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setExtras(childStyle?.let { Bundle().apply { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, it) } })
                .setTitle(title.lowercase())
                .setSubtitle(subtitle?.lowercase())
                .setArtworkUri(icon?.let(::resourceUri) ?: artworkKey?.let { ArtworkProvider.uriFor(context, it) })
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(type)
                .build(),
        )
        .build()

    /**
     * A song row. Plex songs say where they stand, so the car never offers
     * something that can't play:
     *   downloaded       Auto's "downloaded" tick
     *   streams          plays normally
     *   offline, no copy greyed out (not playable), "needs a connection"
     */
    private fun playable(parent: String, song: Song): MediaItem {
        val downloaded = song.isPlex && song.id in container.plexDownloads.downloaded.value
        val canPlay = !song.isPlex || downloaded || container.plex.streamUrl(song.remotePath) != null
        return MediaItem.Builder()
            .setMediaId(parent + SEP + song.id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title.lowercase())
                    .setArtist(if (canPlay) song.artist.lowercase() else "${song.artist.lowercase()} · needs a connection")
                    .setAlbumTitle(song.album.lowercase())
                    .setArtworkUri(ArtworkProvider.uriFor(context, song.artworkKey))
                    .setExtras(if (downloaded) Bundle().apply { putLong(EXTRA_DOWNLOAD_STATUS, STATUS_DOWNLOADED) } else null)
                    .setIsBrowsable(false)
                    .setIsPlayable(canPlay)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build(),
            )
            .build()
    }

    /** An album's cover tile. [detail] is the line under its name: normally whose album it is. */
    private fun albumFolder(album: Album, detail: String = album.artist) =
        folder(ALBUM + album.id, album.title, MediaMetadata.MEDIA_TYPE_ALBUM, subtitle = detail, artworkKey = album.artworkKey)

    /** An artist's tile, showing their newest album's cover. Opens to a grid of their albums. */
    private fun artistFolder(artist: Artist) = folder(
        ARTIST + artist.name,
        artist.name,
        MediaMetadata.MEDIA_TYPE_ARTIST,
        subtitle = albumCount(artist.albums.size),
        artworkKey = artist.albums.firstOrNull()?.artworkKey,
        childStyle = GRID,
    )

    /**
     * A line of text in a list (an empty state). Marked "browsable" only
     * because car screens hide rows that are neither browsable nor playable
     * (seen on the car emulator: the list said "media isn't available"
     * instead). Opening it shows an empty list.
     */
    private fun note(title: String, subtitle: String) = MediaItem.Builder()
        .setMediaId(NOTE + title)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build(),
        )
        .build()

    /**
     * Puts this row under a small heading in Auto's list. Rows next to each
     * other with the same heading share it:
     *
     *   MADE FOR YOU   most played · recently played
     *   YOURS          road trip · sunday morning
     */
    private fun MediaItem.inGroup(title: String): MediaItem {
        val extras = Bundle(mediaMetadata.extras ?: Bundle.EMPTY).apply { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, title) }
        return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }

    private fun resourceUri(name: String): Uri =
        Uri.Builder().scheme(android.content.ContentResolver.SCHEME_ANDROID_RESOURCE).authority(context.packageName).appendPath("drawable").appendPath(name).build()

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

    /** "shuffle" at the top of an album, artist or playlist. Its id: "shuffle-in:<folder>|". */
    private fun shuffleRow(parent: String, count: Int) = MediaItem.Builder()
        .setMediaId(SHUFFLE_IN + parent + SEP)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("shuffle")
                .setSubtitle(songCount(count))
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
        const val SHUFFLE_IN = "shuffle-in:"
        const val NOTE = "note:"
        val TABS = setOf(RECENT, ALBUMS, ARTISTS)
        const val SEARCH_FOLDER_LIMIT = 10

        /** Auto's "downloaded" tick on a row (MediaDescriptionCompat's key and value; Media3 has no constant for it). */
        const val EXTRA_DOWNLOAD_STATUS = "android.media.extra.DOWNLOAD_STATUS"
        const val STATUS_DOWNLOADED = 2L
        const val GRID = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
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
