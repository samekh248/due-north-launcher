package app.duenorth.launcher.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.ContextMenuTokens
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.components.ContextMenu
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
import app.duenorth.launcher.core.designsystem.components.DueNorthTextField
import app.duenorth.launcher.data.music.library.Album
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.Artist
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.MusicShortcutRef
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.songCount

/*
 * Press and hold a song or an album for its menu:
 *
 *   ┌──────────────────────────┐
 *   │ NORTHERN LIGHTS          │
 *   │ play next                │
 *   │ add to queue             │
 *   │ add to playlist…         │ ──▶ the playlist picker (a small dialog)
 *   │ go to album              │
 *   │ go to artist             │
 *   └──────────────────────────┘
 *
 * Each screen keeps one [MusicMenus]: which row's menu is open, and whether
 * the playlist picker is showing. The menu pops up beside the row you held
 * (it's drawn inside that row's list item); the picker is screen-wide, so
 * [MusicMenuHost] goes once at the screen's root.
 */

/** Which menu is open on this screen. One at a time, so one small object. */
@Stable
class MusicMenus {
    /** The row whose menu is showing (a key unique within the screen), or null. */
    var openFor by mutableStateOf<String?>(null)

    /** Songs waiting for "add to playlist…" to pick a playlist, or null. */
    var addingToPlaylist by mutableStateOf<List<Song>?>(null)

    fun close() {
        openFor = null
    }
}

@Composable
fun rememberMusicMenus(): MusicMenus = remember { MusicMenus() }

/** The screen-wide parts of the menus. Put it once, anywhere in the screen. */
@Composable
fun MusicMenuHost(menus: MusicMenus) {
    val songs = menus.addingToPlaylist ?: return
    AddToPlaylistDialog(songs, onDismiss = { menus.addingToPlaylist = null })
}

/**
 * A song's menu. [onOpenAlbum] / [onOpenArtist] null leaves out "go to …"
 * (e.g. on the album's own screen). [extra] adds screen-specific words,
 * like "remove from playlist".
 */
@Composable
fun SongMenu(
    song: Song,
    menus: MusicMenus,
    onOpenAlbum: ((Album) -> Unit)?,
    onOpenArtist: ((String) -> Unit)?,
    extra: List<ContextMenuItem> = emptyList(),
) {
    val container = appContainer()
    val player = container.musicPlayer
    val libraryState by container.musicLibrary.state.collectAsStateWithLifecycle()
    val library = (libraryState as? LibraryState.Ready)?.library
    val album = library?.album(MusicLibrary.albumId(song.albumArtist, song.album))
    val quickAccess = musicQuickAccessItem(MusicShortcutRef.song(song)) // a music mode
    val items = buildList {
        add(ContextMenuItem("play next") { player.playNext(listOf(song)) })
        add(ContextMenuItem("add to queue") { player.addToQueue(listOf(song)) })
        add(ContextMenuItem("add to playlist…") { menus.addingToPlaylist = listOf(song) })
        downloadItem(listOf(song))?.let(::add)
        if (onOpenAlbum != null && album != null) add(ContextMenuItem("go to album") { onOpenAlbum(album) })
        if (onOpenArtist != null) add(ContextMenuItem("go to artist") { onOpenArtist(song.artist) })
        quickAccess?.let(::add)
        addAll(extra)
    }
    ContextMenu(title = song.title.lowercase(), items = items, onDismiss = menus::close)
}

/** An artist's menu (hold an artist on the hub): play all of their songs, or keep them in quick access. */
@Composable
fun ArtistMenu(artist: Artist, menus: MusicMenus) {
    val player = appContainer().musicPlayer
    val quickAccess = musicQuickAccessItem(MusicShortcutRef.artist(artist.name)) // a music mode
    val items = listOfNotNull(
        ContextMenuItem("shuffle") { player.play(artist.songs, shuffle = true) },
        ContextMenuItem("play next") { player.playNext(artist.songs) },
        ContextMenuItem("add to queue") { player.addToQueue(artist.songs) },
        quickAccess,
    )
    ContextMenu(title = artist.name.lowercase(), items = items, onDismiss = menus::close)
}

/** An album's menu: the same words, for all of its songs. */
@Composable
fun AlbumMenu(album: Album, menus: MusicMenus, onOpenArtist: ((String) -> Unit)?) {
    val player = appContainer().musicPlayer
    val quickAccess = musicQuickAccessItem(MusicShortcutRef.album(album)) // a music mode
    val items = buildList {
        add(ContextMenuItem("play next") { player.playNext(album.songs) })
        add(ContextMenuItem("add to queue") { player.addToQueue(album.songs) })
        add(ContextMenuItem("add to playlist…") { menus.addingToPlaylist = album.songs })
        downloadItem(album.songs)?.let(::add)
        if (onOpenArtist != null) add(ContextMenuItem("go to artist") { onOpenArtist(album.artist) })
        quickAccess?.let(::add)
    }
    ContextMenu(title = album.title.lowercase(), items = items, onDismiss = menus::close)
}

/**
 * "download for offline" (or "downloading…") for the Plex songs among
 * [songs]. Null when none are from Plex (songs on the phone are always
 * offline) or when they're all saved already: removing downloads happens in
 * one place, music › downloads.
 */
@Composable
fun downloadItem(songs: List<Song>, onOpenActiveDownloads: (() -> Unit)? = null): ContextMenuItem? {
    val downloads = appContainer().plexDownloads
    val downloaded by downloads.downloaded.collectAsStateWithLifecycle()
    val pending by downloads.pending.collectAsStateWithLifecycle()
    val plexSongs = songs.filter { it.isPlex }
    if (plexSongs.isEmpty()) return null
    return when {
        plexSongs.all { it.id in downloaded } -> null
        // While downloading: opens the downloads manager, where it can be paused or cancelled.
        plexSongs.any { it.id in pending } -> ContextMenuItem("downloading…", enabled = onOpenActiveDownloads != null) { onOpenActiveDownloads?.invoke() }
        else -> ContextMenuItem("download for offline") { downloads.download(plexSongs) }
    }
}

/** "on plex", "downloading 3 of 12", "downloaded", or null for songs on the phone. */
@Composable
fun plexStatus(songs: List<Song>): String? {
    val downloads = appContainer().plexDownloads
    val downloaded by downloads.downloaded.collectAsStateWithLifecycle()
    val pending by downloads.pending.collectAsStateWithLifecycle()
    val plexSongs = songs.filter { it.isPlex }
    if (plexSongs.isEmpty()) return null
    val done = plexSongs.count { it.id in downloaded }
    return when {
        plexSongs.any { it.id in pending } -> "downloading $done of ${plexSongs.size}"
        done == plexSongs.size -> "downloaded"
        done > 0 -> "$done of ${plexSongs.size} downloaded"
        else -> "on plex"
    }
}

// ── Playlist picker ─────────────────────────────────────────────────────────

/**
 *   ┌──────────────────────────────┐
 *   │ ADD 12 SONGS TO              │
 *   │ new playlist name…   create  │  ← type a name to start a new one
 *   │ road trip          14 songs  │  ← or tap one you have
 *   │ quiet mornings      8 songs  │
 *   └──────────────────────────────┘
 */
@Composable
private fun AddToPlaylistDialog(songs: List<Song>, onDismiss: () -> Unit) {
    val store = appContainer().playlists
    val playlists by store.playlists.collectAsStateWithLifecycle()
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    MusicDialog(
        title = if (songs.size == 1) "add to playlist" else "add ${songCount(songs.size)} to",
        onDismiss = onDismiss,
    ) {
        NameField(
            placeholder = "new playlist name…",
            confirmLabel = "create",
            autoFocus = playlists.isEmpty(),
            onConfirm = { name ->
                store.create(name, songs)
                onDismiss()
            },
        )
        LazyColumn(Modifier.heightIn(max = MusicLayout.PickerMaxHeight)) {
            items(playlists, key = { it.id }) { playlist ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = ContextMenuTokens.RowHeight)
                        .clickable(onClickLabel = "add to ${playlist.name}", role = Role.Button) {
                            store.add(playlist.id, songs)
                            onDismiss()
                        }
                        .padding(horizontal = ContextMenuTokens.PaddingX),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MusicLayout.PickerRowGap),
                ) {
                    Text(
                        playlist.name.lowercase(),
                        style = type.itemNameSmall,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(songCount(playlist.songIds.size), style = type.status.tabular(), color = colors.accentText)
                }
            }
        }
    }
}

/** A one-field dialog for naming or renaming a playlist. */
@Composable
fun NameDialog(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    MusicDialog(title = title, onDismiss = onDismiss) {
        NameField(
            placeholder = "playlist name…",
            confirmLabel = confirmLabel,
            initial = initial,
            autoFocus = true,
            onConfirm = { name ->
                onConfirm(name)
                onDismiss()
            },
        )
    }
}

/**
 * The sheet both dialogs sit on: the same look as the press-and-hold menu
 * (glass fallback tint, hairline edge, small-caps title).
 */
@Composable
private fun MusicDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = DueNorthTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(ContextMenuTokens.Corner)
        Column(
            Modifier
                .widthIn(min = ContextMenuTokens.MinWidth)
                .fillMaxWidth()
                .clip(shape)
                .background(colors.wellFallback.compositeOver(colors.background))
                .border(ContextMenuTokens.Edge, colors.text.copy(alpha = ContextMenuTokens.EDGE_ALPHA), shape)
                .padding(vertical = ContextMenuTokens.SheetPaddingY),
        ) {
            Text(
                text = title.uppercase(),
                style = DueNorthTheme.type.label,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(
                    start = ContextMenuTokens.PaddingX,
                    end = ContextMenuTokens.PaddingX,
                    top = ContextMenuTokens.SheetPaddingY,
                    bottom = ContextMenuTokens.TitleGap,
                ),
            )
            content()
        }
    }
}

/** A text field with its action word at the end. The word stays dim until there's a name. */
@Composable
private fun NameField(
    placeholder: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    initial: String = "",
    autoFocus: Boolean = false,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val state = rememberTextFieldState(initialText = initial)
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
    val name = state.text.toString().trim()
    val ready = name.isNotEmpty()
    val confirm = { if (ready) onConfirm(name) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ContextMenuTokens.RowHeight)
            .padding(start = ContextMenuTokens.PaddingX),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fieldStyle = type.itemNameSmall.copy(color = colors.text)
        DueNorthTextField(
            state = state,
            placeholder = placeholder,
            inputTransformation = InputTransformation.maxLength(PLAYLIST_NAME_MAX),
            textStyle = fieldStyle,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { confirm() },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .semantics { contentDescription = placeholder.removeSuffix("…") },
        )
        Text(
            text = confirmLabel,
            style = type.itemNameSmall,
            color = if (ready) colors.text else colors.textSecondary,
            modifier = Modifier
                .heightIn(min = ContextMenuTokens.RowHeight)
                .clickable(enabled = ready, role = Role.Button, onClick = confirm)
                .padding(horizontal = ContextMenuTokens.PaddingX, vertical = ContextMenuTokens.PaddingY),
        )
    }
}

private const val PLAYLIST_NAME_MAX = 60
