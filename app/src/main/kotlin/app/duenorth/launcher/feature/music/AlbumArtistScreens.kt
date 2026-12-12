package app.duenorth.launcher.feature.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.albumTitle
import app.duenorth.launcher.core.designsystem.byline
import app.duenorth.launcher.core.designsystem.components.SectionLabel
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.library.Album
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.formatLongDuration
import app.duenorth.launcher.data.music.library.formatTrackTime
import app.duenorth.launcher.data.music.library.songCount

/**
 * One album:
 *
 *   [ art ]
 *   the long road                    ← 40sp
 *   harbor & pine                    ← tap for the artist
 *   2024 · 12 songs · 48 min         ← accent: data
 *   ( ▶ play )  ⤮ shuffle  + queue
 *   1  almost home             3:41
 *   ▮▮ northern lights         4:05  ← playing: accent bars
 */
@Composable
fun AlbumScreen(
    albumId: String,
    onOpenArtist: (String) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenActiveDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = appContainer()
    val libraryState by container.musicLibrary.state.collectAsStateWithLifecycle()
    val player by container.musicPlayer.state.collectAsStateWithLifecycle()
    val album = (libraryState as? LibraryState.Ready)?.library?.album(albumId)
    if (album == null) {
        MusicMessage("this album isn't on the phone any more.", modifier)
        return
    }
    val musicPlayer = container.musicPlayer
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()
    val menus = rememberMusicMenus()

    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = DueNorthLayout.RowInset).entrance(entrance, 0)) {
                    AlbumArt(album.artworkKey, album.title, Modifier.size(MusicLayout.ArtAlbum), large = true)
                    Spacer(Modifier.height(MusicLayout.HeaderArtGap))
                    Text(album.title.lowercase(), style = type.albumTitle, color = colors.text, modifier = Modifier.semantics { heading() })
                    Text(
                        album.artist.lowercase(),
                        style = type.byline,
                        color = colors.textSecondary,
                        modifier = Modifier.clickable(onClickLabel = "open artist", role = Role.Button) { onOpenArtist(album.artist) },
                    )
                    val plex = plexStatus(album.songs)
                    Text(
                        listOfNotNull(albumStatus(album), plex).joinToString(" · "),
                        style = type.status.tabular(),
                        color = colors.accentText,
                        modifier = Modifier.padding(top = MusicLayout.HeaderStatusGap),
                    )
                }
            }
            item(key = "actions") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = MusicLayout.ActionRowPadding).entrance(entrance, 1),
                    horizontalArrangement = Arrangement.spacedBy(MusicLayout.ActionRowGap),
                ) {
                    ActionWord("play", DueNorthIcons.Play, ringed = true, onClick = {
                        musicPlayer.play(album.songs)
                        onOpenNowPlaying()
                    })
                    ActionWord("shuffle", MusicIcons.Shuffle, onClick = {
                        musicPlayer.play(album.songs, shuffle = true)
                        onOpenNowPlaying()
                    })
                    ActionWord("queue", MusicIcons.Plus, onClick = { musicPlayer.addToQueue(album.songs) })
                    ActionWord("playlist", MusicIcons.Playlist, onClick = { menus.addingToPlaylist = album.songs })
                    // Plex albums: save them for offline (or take the copy off the phone).
                    downloadItem(album.songs, onOpenActiveDownloads)?.let { item ->
                        ActionWord(if (item.label == "download for offline") "download" else item.label, MusicIcons.Download, onClick = item.onClick)
                    }
                }
            }
            items(album.songs.size, key = { album.songs[it].id }) { i ->
                val song = album.songs[i]
                Box {
                    SongRow(
                        song = song,
                        isCurrent = player.current?.id == song.id,
                        leadingNumber = if (song.track > 0) song.track else i + 1,
                        // Compilation albums: show who sings each track.
                        detail = song.artist.lowercase().takeIf { !song.artist.equals(album.artist, ignoreCase = true) },
                        trailing = formatTrackTime(song.durationMs),
                        onClick = { musicPlayer.play(album.songs, i) },
                        onLongClick = { menus.openFor = song.id },
                        modifier = Modifier.entrance(entrance, 2 + i),
                    )
                    // Already on the album: its menu offers the artist, not the album.
                    if (menus.openFor == song.id) SongMenu(song, menus, onOpenAlbum = null, onOpenArtist = onOpenArtist)
                }
            }
        }
        MiniPlayer(player, onOpenNowPlaying, musicPlayer::togglePlayPause, Modifier.padding(horizontal = DueNorthLayout.ContentPadding))
    }
    MusicMenuHost(menus)
}

/**
 * One artist: their albums as a strip, then every song A–Z.
 * (The shell shows their name as the giant ghost word.)
 */
@Composable
fun ArtistScreen(name: String, onOpenAlbum: (Album) -> Unit, onOpenNowPlaying: () -> Unit, modifier: Modifier = Modifier) {
    val container = appContainer()
    val libraryState by container.musicLibrary.state.collectAsStateWithLifecycle()
    val player by container.musicPlayer.state.collectAsStateWithLifecycle()
    val artist = (libraryState as? LibraryState.Ready)?.library?.artist(name)
    if (artist == null) {
        MusicMessage("no songs by this artist on the phone any more.", modifier)
        return
    }
    val musicPlayer = container.musicPlayer
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()
    val menus = rememberMusicMenus()

    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = DueNorthLayout.RowInset).entrance(entrance, 0)) {
                    Text(artist.name.lowercase(), style = type.albumTitle, color = colors.text, modifier = Modifier.semantics { heading() })
                    Text(artistStatus(artist.albums.size, artist.songs.size), style = type.status, color = colors.accentText)
                }
            }
            item(key = "actions") {
                Row(Modifier.padding(vertical = MusicLayout.ActionRowPadding).entrance(entrance, 1), horizontalArrangement = Arrangement.spacedBy(MusicLayout.ActionRowGap)) {
                    ActionWord("play all", DueNorthIcons.Play, ringed = true, onClick = {
                        musicPlayer.play(artist.songs)
                        onOpenNowPlaying()
                    })
                    ActionWord("shuffle", MusicIcons.Shuffle, onClick = {
                        musicPlayer.play(artist.songs, shuffle = true)
                        onOpenNowPlaying()
                    })
                }
            }
            if (artist.albums.isNotEmpty()) {
                item(key = "albums-label") { SectionLabel("albums", Modifier.entrance(entrance, 2)) }
                item(key = "albums") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(MusicLayout.StripGap),
                        contentPadding = PaddingValues(horizontal = DueNorthLayout.RowInset, vertical = MusicLayout.StripPaddingY),
                        modifier = Modifier.entrance(entrance, 3),
                    ) {
                        items(artist.albums, key = { it.id }) { album ->
                            Box {
                                AlbumTile(album, MusicLayout.ArtSmall, onClick = { onOpenAlbum(album) }, onLongClick = { menus.openFor = "album-${album.id}" })
                                if (menus.openFor == "album-${album.id}") AlbumMenu(album, menus, onOpenArtist = null)
                            }
                        }
                    }
                }
            }
            item(key = "songs-label") { SectionLabel("songs", Modifier.entrance(entrance, 4)) }
            items(artist.songs.size, key = { artist.songs[it].id }) { i ->
                val song = artist.songs[i]
                Box {
                    SongRow(
                        song = song,
                        isCurrent = player.current?.id == song.id,
                        detail = song.album.lowercase(),
                        onClick = { musicPlayer.play(artist.songs, i) },
                        onLongClick = { menus.openFor = song.id },
                        modifier = Modifier.entrance(entrance, 5 + i),
                    )
                    if (menus.openFor == song.id) SongMenu(song, menus, onOpenAlbum = onOpenAlbum, onOpenArtist = null)
                }
            }
        }
        MiniPlayer(player, onOpenNowPlaying, musicPlayer::togglePlayPause, Modifier.padding(horizontal = DueNorthLayout.ContentPadding))
    }
    MusicMenuHost(menus)
}

/** "2024 · 12 songs · 48 min" (the year is left out when unknown). */
private fun albumStatus(album: Album): String =
    listOfNotNull(album.year.takeIf { it > 0 }?.toString(), songCount(album.songs.size), formatLongDuration(album.durationMs))
        .joinToString(" · ")
