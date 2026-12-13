package app.duenorth.launcher.feature.music

import app.duenorth.launcher.data.music.library.MusicQuickAccess
import app.duenorth.launcher.data.music.library.MusicShortcutRef
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.albumTitle
import app.duenorth.launcher.core.designsystem.components.ContextMenu
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.components.SectionLabel
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.library.Album
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.PlayHistory
import app.duenorth.launcher.data.music.library.PlayRecord
import app.duenorth.launcher.data.music.library.Playlist
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.formatLongDuration
import app.duenorth.launcher.data.music.library.songCount
import app.duenorth.launcher.data.music.plex.PlexAccount
import app.duenorth.launcher.data.music.plex.PlexPlaylist
import app.duenorth.launcher.data.music.plex.PlexState

/*
 * Playlists: the hub's fifth pivot, and one playlist's own screen.
 *
 *   PLAYLISTS pivot                      one playlist
 *   + new playlist                       road trip                ← 40sp
 *   ⟳ most played        50 songs        14 songs · 52 min        ← accent: data
 *   ⟳ recently played    50 songs        ( ▶ play ) ⤮ shuffle ✎ rename 🗑 delete
 *   YOUR PLAYLISTS                       almost home
 *   road trip            14 songs        northern lights
 *   quiet mornings        8 songs        …
 *   FROM PLEX
 *   chill mix            40 songs
 *
 * "most played" and "recently played" build themselves from your play
 * history (PlayHistory). Yours are kept in PlaylistStore. "from plex" are
 * your server's playlists (made in Plexamp or Plex), read at each sync.
 *
 * Plex offline mode: the library then holds only downloaded Plex songs (and
 * the phone's own), so every playlist shows only what plays offline, and a
 * playlist with nothing playable steps out of the list:
 *
 *   online                         offline mode
 *   road trip         14 songs     road trip          6 songs   ← 6 downloaded
 *   gym               20 songs     (gone: nothing downloaded)
 *   new one           empty        new one            empty     ← truly empty: stays
 *
 * Rows slide out and back in (animateItem) as you switch, never jump.
 */

/** Ids of the two automatic playlists. Yours are UUIDs, so these never clash. */
const val AUTO_MOST_PLAYED = "auto:most"
const val AUTO_RECENTLY_PLAYED = MusicQuickAccess.RECENTLY_PLAYED_ID

/** What a playlist screen shows: a name and its songs, whichever kind it is. */
private data class ShownPlaylist(val name: String, val songs: List<Song>, val editable: Boolean, val about: String? = null)

private fun resolve(
    id: String,
    library: MusicLibrary,
    plays: Map<String, PlayRecord>,
    playlists: List<Playlist>,
    plexPlaylists: List<PlexPlaylist>,
    plex: PlexAccount,
): ShownPlaylist? =
    when {
        id.startsWith(PlexPlaylist.ID_PREFIX) -> plexPlaylists.firstOrNull { it.id == id }?.let {
            ShownPlaylist(it.name, plex.playlistSongs(it, library), editable = false, about = if (it.smart) "smart playlist on plex" else "from plex")
        }
        else -> resolveOwn(id, library, plays, playlists)
    }

private fun resolveOwn(id: String, library: MusicLibrary, plays: Map<String, PlayRecord>, playlists: List<Playlist>): ShownPlaylist? =
    when (id) {
        AUTO_MOST_PLAYED -> ShownPlaylist("most played", PlayHistory.mostPlayed(plays, library), editable = false, about = "from your play history")
        AUTO_RECENTLY_PLAYED -> ShownPlaylist("recently played", PlayHistory.recentlyPlayed(plays, library), editable = false, about = "from your play history")
        else -> playlists.firstOrNull { it.id == id }?.let { ShownPlaylist(it.name, it.songs(library), editable = true) }
    }

private fun playlistStatus(songs: List<Song>): String =
    if (songs.isEmpty()) "empty" else "${songCount(songs.size)} · ${formatLongDuration(songs.sumOf { it.durationMs })}"

// ── The pivot ───────────────────────────────────────────────────────────────

@Composable
internal fun PlaylistsPage(library: MusicLibrary, onOpenPlaylist: (id: String, name: String) -> Unit, onOpenDownloads: () -> Unit) {
    val container = appContainer()
    val store = container.playlists
    val player = container.musicPlayer
    val playlists by store.playlists.collectAsStateWithLifecycle()
    val plays by container.playHistory.plays.collectAsStateWithLifecycle()
    val plexPlaylists by container.plex.playlists.collectAsStateWithLifecycle()
    val plexState by container.plex.state.collectAsStateWithLifecycle()
    val offline = container.settingsRepository.settings.collectAsStateWithLifecycle().value?.plexOffline == true
    // Each playlist with the songs that can play right now, worked out once per change.
    // Offline, one of yours with songs but none on hand is hidden; one you just
    // made (no songs yet) stays, so "new playlist" never seems to do nothing.
    val yours = remember(playlists, library, offline) {
        playlists.map { it to it.songs(library) }.filter { (p, songs) -> !offline || songs.isNotEmpty() || p.songIds.isEmpty() }
    }
    // A Plex playlist with nothing playable is hidden (online that never happens).
    val fromPlex = remember(plexPlaylists, library) {
        plexPlaylists.map { it to container.plex.playlistSongs(it, library) }.filter { (_, songs) -> songs.isNotEmpty() }
    }
    // How many played songs are still in the library (both automatic playlists hold the same songs).
    val playedCount = remember(plays, library) { PlayHistory.recentlyPlayed(plays, library).size }
    // Reduce motion: rows still fade in and out, but don't slide.
    val fullMotion = DueNorthTheme.motion.fullMotion
    val placement: FiniteAnimationSpec<IntOffset>? = if (fullMotion) spring(stiffness = Spring.StiffnessMediumLow) else null
    val downloadsStatus = downloadsSummary()
    val entrance = rememberEntrance()
    val menus = rememberMusicMenus()
    var naming by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Playlist?>(null) }

    LazyColumn(contentPadding = listPadding()) {
        item(key = "new") {
            ListRow(
                name = "new playlist",
                icon = MusicIcons.Plus,
                status = "or hold any song and pick add to playlist",
                onClick = { naming = true },
                modifier = Modifier.entrance(entrance, 0),
            )
        }
        // Plex: what's saved on the phone, and offline mode.
        if (plexState is PlexState.SignedIn) {
            item(key = "downloads") {
                ListRow(
                    name = "downloads",
                    icon = MusicIcons.Download,
                    status = downloadsStatus,
                    onClick = onOpenDownloads,
                    modifier = Modifier.entrance(entrance, 0),
                )
            }
        }
        if (playedCount > 0) {
            item(key = "most") {
                ListRow(
                    name = "most played",
                    icon = MusicIcons.Playlist,
                    status = songCount(playedCount),
                    onClick = { onOpenPlaylist(AUTO_MOST_PLAYED, "most played") },
                    modifier = Modifier.animateItem(placementSpec = placement).entrance(entrance, 1),
                )
            }
            item(key = "recent") {
                ListRow(
                    name = "recently played",
                    icon = MusicIcons.Playlist,
                    status = songCount(playedCount),
                    onClick = { onOpenPlaylist(AUTO_RECENTLY_PLAYED, "recently played") },
                    modifier = Modifier.animateItem(placementSpec = placement).entrance(entrance, 2),
                )
            }
        }
        if (yours.isNotEmpty()) {
            item(key = "yours-label") { SectionLabel("your playlists", Modifier.animateItem(placementSpec = placement).entrance(entrance, 3)) }
        }
        itemsIndexed(yours, key = { _, it -> it.first.id }) { index, (playlist, songs) ->
            Box(Modifier.animateItem(placementSpec = placement)) {
                ListRow(
                    name = playlist.name.lowercase(),
                    status = playlistStatus(songs),
                    onClick = { onOpenPlaylist(playlist.id, playlist.name) },
                    onLongClick = { menus.openFor = playlist.id },
                    onLongClickLabel = "more options",
                    modifier = Modifier.entrance(entrance, 4 + index),
                )
                if (menus.openFor == playlist.id) {
                    val quickAccess = musicQuickAccessItem(MusicShortcutRef.playlist(playlist.id)) // a music mode
                    ContextMenu(
                        title = playlist.name.lowercase(),
                        items = listOfNotNull(
                            ContextMenuItem("play", enabled = songs.isNotEmpty()) { player.play(songs) },
                            ContextMenuItem("play next", enabled = songs.isNotEmpty()) { player.playNext(songs) },
                            ContextMenuItem("add to queue", enabled = songs.isNotEmpty()) { player.addToQueue(songs) },
                            ContextMenuItem("rename") { renaming = playlist },
                            ContextMenuItem("delete") { store.delete(playlist.id) },
                            quickAccess,
                        ),
                        onDismiss = menus::close,
                    )
                }
            }
        }

        if (fromPlex.isNotEmpty()) {
            item(key = "plex-label") { SectionLabel("from plex", Modifier.animateItem(placementSpec = placement).entrance(entrance, 4 + yours.size)) }
        }
        itemsIndexed(fromPlex, key = { _, it -> it.first.id }) { index, (playlist, songs) ->
            Box(Modifier.animateItem(placementSpec = placement)) {
                ListRow(
                    name = playlist.name.lowercase(),
                    icon = MusicIcons.Server,
                    status = listOfNotNull(playlistStatus(songs), "smart".takeIf { playlist.smart }).joinToString(" · "),
                    onClick = { onOpenPlaylist(playlist.id, playlist.name) },
                    onLongClick = { menus.openFor = playlist.id },
                    onLongClickLabel = "more options",
                    modifier = Modifier.entrance(entrance, 5 + yours.size + index),
                )
                if (menus.openFor == playlist.id) {
                    val quickAccess = musicQuickAccessItem(MusicShortcutRef.playlist(playlist.id)) // a music mode
                    ContextMenu(
                        title = playlist.name.lowercase(),
                        items = listOfNotNull(
                            ContextMenuItem("play", enabled = songs.isNotEmpty()) { player.play(songs) },
                            ContextMenuItem("shuffle", enabled = songs.isNotEmpty()) { player.play(songs, shuffle = true) },
                            ContextMenuItem("add to queue", enabled = songs.isNotEmpty()) { player.addToQueue(songs) },
                            downloadItem(songs),
                            quickAccess,
                        ),
                        onDismiss = menus::close,
                    )
                }
            }
        }
    }

    if (naming) {
        NameDialog("new playlist", initial = "", confirmLabel = "create", onConfirm = { store.create(it) }, onDismiss = { naming = false })
    }
    renaming?.let { playlist ->
        NameDialog("rename", initial = playlist.name, confirmLabel = "save", onConfirm = { store.rename(playlist.id, it) }, onDismiss = { renaming = null })
    }
}

// ── One playlist ────────────────────────────────────────────────────────────

@Composable
fun PlaylistScreen(
    playlistId: String,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (String) -> Unit,
    onDeleted: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenActiveDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = appContainer()
    val libraryState by container.musicLibrary.state.collectAsStateWithLifecycle()
    val player by container.musicPlayer.state.collectAsStateWithLifecycle()
    val playlists by container.playlists.playlists.collectAsStateWithLifecycle()
    val plays by container.playHistory.plays.collectAsStateWithLifecycle()
    val plexPlaylists by container.plex.playlists.collectAsStateWithLifecycle()
    val library = (libraryState as? LibraryState.Ready)?.library ?: MusicLibrary.Empty
    val resolved = remember(playlistId, library, plays, playlists, plexPlaylists) {
        resolve(playlistId, library, plays, playlists, plexPlaylists, container.plex)
    }
    // Keep showing the last good version while the screen animates away after "delete".
    var lastShown by remember { mutableStateOf<ShownPlaylist?>(null) }
    if (resolved != null) lastShown = resolved
    val shown = resolved ?: lastShown
    if (shown == null) {
        MusicMessage("this playlist is gone.", modifier)
        return
    }
    val musicPlayer = container.musicPlayer
    val store = container.playlists
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()
    val menus = rememberMusicMenus()
    var renaming by rememberSaveable { mutableStateOf(false) }
    val songs = shown.songs

    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = DueNorthLayout.RowInset).entrance(entrance, 0)) {
                    Text(shown.name.lowercase(), style = type.albumTitle, color = colors.text, modifier = Modifier.semantics { heading() })
                    Text(
                        listOfNotNull(playlistStatus(songs), plexStatus(songs), shown.about).joinToString(" · "),
                        style = type.status.tabular(),
                        color = colors.accentText,
                    )
                }
            }
            item(key = "actions") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = MusicLayout.ActionRowPadding).entrance(entrance, 1), horizontalArrangement = Arrangement.spacedBy(MusicLayout.ActionRowGap)) {
                    if (songs.isNotEmpty()) {
                        ActionWord("play", DueNorthIcons.Play, ringed = true, onClick = {
                            musicPlayer.play(songs)
                            onOpenNowPlaying()
                        })
                        ActionWord("shuffle", MusicIcons.Shuffle, onClick = {
                            musicPlayer.play(songs, shuffle = true)
                            onOpenNowPlaying()
                        })
                    }
                    downloadItem(songs, onOpenActiveDownloads)?.let { item ->
                        ActionWord(if (item.label == "download for offline") "download" else item.label, MusicIcons.Download, onClick = item.onClick)
                    }
                    if (shown.editable) {
                        ActionWord("rename", MusicIcons.Edit, onClick = { renaming = true })
                        ActionWord("delete", MusicIcons.Trash, onClick = {
                            onDeleted() // leave first, so the screen doesn't flash "gone"
                            store.delete(playlistId)
                        })
                    }
                }
            }
            if (songs.isEmpty()) {
                item(key = "empty") {
                    MusicMessage(
                        when {
                            // Offline mode, and none of this plex playlist's songs are downloaded.
                            playlistId.startsWith(PlexPlaylist.ID_PREFIX) -> "none of these songs are downloaded. switch offline mode off to stream them."
                            shown.editable -> "nothing here yet. hold any song or album and pick add to playlist."
                            else -> "play some music and it shows up here."
                        },
                    )
                }
            }
            items(songs.size, key = { songs[it].id }) { i ->
                val song = songs[i]
                Box(Modifier.animateItem()) {
                    SongRow(
                        song = song,
                        isCurrent = player.current?.id == song.id,
                        showArt = true,
                        onClick = { musicPlayer.play(songs, i) },
                        onLongClick = { menus.openFor = song.id },
                        modifier = Modifier.entrance(entrance, 2 + i),
                    )
                    if (menus.openFor == song.id) {
                        SongMenu(
                            song, menus, onOpenAlbum, onOpenArtist,
                            extra = if (shown.editable) listOf(ContextMenuItem("remove from playlist") { store.remove(playlistId, song.id) }) else emptyList(),
                        )
                    }
                }
            }
        }
        MiniPlayer(player, onOpenNowPlaying, musicPlayer::togglePlayPause, Modifier.padding(horizontal = DueNorthLayout.ContentPadding))
    }
    MusicMenuHost(menus)
    if (renaming) {
        NameDialog("rename", initial = shown.name, confirmLabel = "save", onConfirm = { store.rename(playlistId, it) }, onDismiss = { renaming = false })
    }
}
