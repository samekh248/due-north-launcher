package app.duenorth.launcher.feature.music

import android.text.format.Formatter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.components.ToggleRow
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
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.songCount
import app.duenorth.launcher.data.music.plex.DownloadPause
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Plex songs saved on the phone, and offline mode.
 *
 *   downloads                                  ← 40sp
 *   128 songs · 1.2 gb                         ← accent: data
 *   offline mode  off                          ← on: only these songs show and play
 *   ( ▶ play all )  ⤮ shuffle  🗑 remove all   ← tap remove all twice to confirm
 *   DOWNLOADING · 3 LEFT
 *   [▪] northern lights   downloading · 42%    ← one song at a time; hold: cancel
 *   [▪] the long road     waiting
 *   COULDN'T DOWNLOAD
 *   [▪] old song          not on your server   ← hold: try again, let go
 *   SAVED
 *   [▪] the long road     12 songs · 140 mb    ← tap: the album · hold: play, remove
 */

/** One album's worth of downloaded songs. */
@Immutable
private data class SavedAlbum(val id: String, val title: String, val artist: String, val artworkKey: String, val songs: List<Song>, val bytes: Long)

@Composable
fun DownloadsScreen(
    onOpenAlbum: (id: String, title: String, artist: String) -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = appContainer()
    val context = LocalContext.current
    val downloads = container.plexDownloads
    val plex = container.plex
    val musicPlayer = container.musicPlayer
    val downloaded by downloads.downloaded.collectAsStateWithLifecycle()
    val pending by downloads.pending.collectAsStateWithLifecycle()
    val failed by downloads.failed.collectAsStateWithLifecycle()
    val progress by downloads.progress.collectAsStateWithLifecycle()
    val paused by downloads.paused.collectAsStateWithLifecycle()
    val plexSongs by plex.songs.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val player by musicPlayer.state.collectAsStateWithLifecycle()
    val offline = settings?.plexOffline == true
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()
    val menus = rememberMusicMenus()
    val scope = rememberCoroutineScope()

    // Group the saved songs by album, with each album's size on disk (read off the main thread).
    val albums by produceState(emptyList<SavedAlbum>(), downloaded, plexSongs) {
        value = withContext(Dispatchers.IO) {
            downloaded.entries
                .mapNotNull { (id, file) -> plex.song(id)?.let { it to file.length() } }
                .groupBy { (song, _) -> MusicLibrary.albumId(song.albumArtist, song.album) }
                .map { (id, entries) ->
                    val songs = entries.map { it.first }.sortedWith(compareBy<Song>({ it.disc }, { it.track }))
                    SavedAlbum(id, songs.first().album, songs.first().albumArtist, songs.first().artworkKey, songs, entries.sumOf { it.second })
                }
                .sortedBy { it.title.lowercase() }
        }
    }
    val allSaved = remember(albums) { albums.flatMap { it.songs } }
    val totalBytes = albums.sumOf { it.bytes }
    val waiting = remember(pending, plexSongs) { pending.mapNotNull(plex::song) }
    val couldNot = remember(failed, plexSongs) { failed.mapNotNull(plex::song) }

    // "remove all" asks for a second tap within a few seconds, instead of a dialog.
    var confirmRemoveAll by remember { mutableStateOf(false) }
    LaunchedEffect(confirmRemoveAll) {
        if (confirmRemoveAll) {
            delay(CONFIRM_MS)
            confirmRemoveAll = false
        }
    }

    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = DueNorthLayout.RowInset).entrance(entrance, 0)) {
                    Text("downloads", style = type.albumTitle, color = colors.text, modifier = Modifier.semantics { heading() })
                    Text(
                        if (allSaved.isEmpty()) "nothing saved yet" else "${songCount(allSaved.size)} · ${Formatter.formatShortFileSize(context, totalBytes).lowercase()}",
                        style = type.status.tabular(),
                        color = colors.accentText,
                    )
                }
            }
            item(key = "offline") {
                ToggleRow(
                    title = "offline mode",
                    sub = if (offline) "only downloaded plex songs show and play. nothing streams or syncs." else "turn on to use only what's saved here, with no connection",
                    on = offline,
                    onClick = { container.settingsRepository.update { it.copy(plexOffline = !it.plexOffline) } },
                    modifier = Modifier.padding(vertical = MusicLayout.OfflineBlockPaddingY).entrance(entrance, 1),
                )
            }
            if (allSaved.isNotEmpty()) {
                item(key = "actions") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = MusicLayout.ActionRowPaddingCompact).entrance(entrance, 2),
                        horizontalArrangement = Arrangement.spacedBy(MusicLayout.ActionRowGap),
                    ) {
                        ActionWord("play all", DueNorthIcons.Play, ringed = true, onClick = {
                            musicPlayer.play(allSaved)
                            onOpenNowPlaying()
                        })
                        ActionWord("shuffle", MusicIcons.Shuffle, onClick = {
                            musicPlayer.play(allSaved, shuffle = true)
                            onOpenNowPlaying()
                        })
                        ActionWord(if (confirmRemoveAll) "tap again to remove" else "remove all", MusicIcons.Trash, onClick = {
                            if (confirmRemoveAll) {
                                confirmRemoveAll = false
                                scope.launch { downloads.removeAll() }
                            } else {
                                confirmRemoveAll = true
                            }
                        })
                    }
                }
            }
            if (waiting.isNotEmpty()) {
                item(key = "pending-label") {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        SectionLabel("downloading · ${waiting.size} left", Modifier.weight(1f))
                        ActionWord("cancel all", MusicIcons.Trash, onClick = { downloads.cancel(pending) })
                    }
                }
                itemsIndexed(waiting, key = { _, s -> "p-${s.id}" }) { i, song ->
                    Box(Modifier.animateItem()) {
                        SongRow(
                            song = song,
                            isCurrent = false,
                            showArt = true,
                            detail = when {
                                offline -> "paused while offline"
                                i > 0 -> "waiting"
                                paused == DownloadPause.STORAGE_FULL -> "paused · phone storage is nearly full"
                                paused == DownloadPause.NO_SERVER -> "can't reach your server · trying again soon"
                                progress?.songId == song.id -> progress?.fraction?.let { "downloading · ${(it * 100).toInt()}%" } ?: "downloading"
                                else -> "waiting"
                            },
                            onClick = { },
                            onLongClick = { menus.openFor = "p-${song.id}" },
                            modifier = Modifier.entrance(entrance, 3 + i),
                        )
                        if (menus.openFor == "p-${song.id}") {
                            ContextMenu(song.title.lowercase(), listOf(ContextMenuItem("cancel download") { downloads.cancel(listOf(song.id)) }), menus::close)
                        }
                    }
                }
            }
            if (couldNot.isNotEmpty()) {
                item(key = "failed-label") {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        SectionLabel("couldn't download", Modifier.weight(1f))
                        ActionWord("try again", MusicIcons.Download, onClick = { downloads.retry(failed) })
                    }
                }
                itemsIndexed(couldNot, key = { _, s -> "f-${s.id}" }) { i, song ->
                    Box(Modifier.animateItem()) {
                        SongRow(
                            song = song,
                            isCurrent = false,
                            showArt = true,
                            detail = "not on your server any more",
                            onClick = { },
                            onLongClick = { menus.openFor = "f-${song.id}" },
                            modifier = Modifier.entrance(entrance, 3 + waiting.size + i),
                        )
                        if (menus.openFor == "f-${song.id}") {
                            ContextMenu(
                                song.title.lowercase(),
                                listOf(
                                    ContextMenuItem("try again") { downloads.retry(listOf(song.id)) },
                                    ContextMenuItem("remove from list") { downloads.cancel(listOf(song.id)) },
                                ),
                                menus::close,
                            )
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item(key = "saved-label") { SectionLabel("saved") }
            }
            itemsIndexed(albums, key = { _, a -> "a-${a.id}" }) { i, album ->
                Box(Modifier.animateItem()) {
                    ListRow(
                        name = album.title.lowercase(),
                        status = "${album.artist.lowercase()} · ${songCount(album.songs.size)} · ${Formatter.formatShortFileSize(context, album.bytes).lowercase()}",
                        leading = { AlbumArt(album.artworkKey, album.title, Modifier.size(MusicLayout.ArtTiny)) },
                        onClick = { onOpenAlbum(album.id, album.title, album.artist) },
                        onLongClick = { menus.openFor = "a-${album.id}" },
                        onLongClickLabel = "more options",
                        modifier = Modifier.entrance(entrance, 4 + waiting.size + i),
                    )
                    if (menus.openFor == "a-${album.id}") {
                        ContextMenu(
                            album.title.lowercase(),
                            listOf(
                                ContextMenuItem("play") { musicPlayer.play(album.songs) },
                                ContextMenuItem("add to queue") { musicPlayer.addToQueue(album.songs) },
                                ContextMenuItem("remove download") { downloads.remove(album.songs) },
                            ),
                            menus::close,
                        )
                    }
                }
            }
            if (allSaved.isEmpty() && waiting.isEmpty() && couldNot.isEmpty()) {
                item(key = "empty") {
                    MusicMessage("hold a plex album, song or playlist and pick download for offline. it's saved here.")
                }
            }
        }
        MiniPlayer(player, onOpenNowPlaying, musicPlayer::togglePlayPause, Modifier.padding(horizontal = DueNorthLayout.ContentPadding))
    }
}

/** The status line under "downloads" on the playlists page. */
@Composable
fun downloadsSummary(): String {
    val container = appContainer()
    val downloaded by container.plexDownloads.downloaded.collectAsStateWithLifecycle()
    val pending by container.plexDownloads.pending.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    return listOfNotNull(
        "offline mode".takeIf { settings?.plexOffline == true },
        if (downloaded.isEmpty()) "nothing saved yet" else "${songCount(downloaded.size)} saved",
        pending.size.takeIf { it > 0 }?.let { "$it downloading" },
    ).joinToString(" · ")
}

private const val CONFIRM_MS = 3_000L
