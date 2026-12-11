package app.duenorth.launcher.feature.music

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.ArrowMenuTokens
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.ArrowMenu
import app.duenorth.launcher.core.designsystem.components.ArrowMenuItem
import app.duenorth.launcher.core.designsystem.components.ContextMenu
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.MusicShortcut
import app.duenorth.launcher.data.music.library.MusicShortcutRef
import app.duenorth.launcher.data.music.library.Song

/*
 * Music only mode's quick access: hold the arrow on the music hub and your
 * music blooms out round it, with settings as the last bubble (music only
 * mode has no home screen, so this is where settings lives).
 *
 *        (settings)
 *      (album)
 *    (artist)
 *   (playlist)
 *   (song)          (→)
 *
 * Tap a bubble: an album, artist or playlist opens; a song plays (from its
 * album, so the next track follows). Hold one: remove it, or move it earlier.
 * Add more from any album, song, artist or playlist's menu ("add to quick access").
 */

/** The settings bubble's key. Can't clash with a music key ("album:…"). */
private const val SETTINGS_KEY = "due-north/settings"

/**
 * The arrow menu for the music hub in music only mode. [onOpen] opens an
 * album, artist or playlist (navigation lives in DueNorthApp); songs just play.
 */
@Composable
fun rememberMusicArrowShortcuts(onOpenSettings: () -> Unit, onOpen: (MusicShortcut) -> Unit): ArrowMenu {
    val container = appContainer()
    val quickAccess = container.musicQuickAccess
    val shortcuts by quickAccess.shortcuts.collectAsStateWithLifecycle()
    val libraryState by container.musicLibrary.state.collectAsStateWithLifecycle()
    // rememberUpdatedState: the menu below is remembered, but should always call the latest lambdas.
    val openSettings by rememberUpdatedState(onOpenSettings)
    val open by rememberUpdatedState(onOpen)
    val library by rememberUpdatedState((libraryState as? LibraryState.Ready)?.library)

    return remember(shortcuts) {
        val settingsBubble = ArrowMenuItem(SETTINGS_KEY, "settings", hasOptions = false) {
            LineIcon(DueNorthIcons.Settings, contentDescription = null, size = ArrowMenuTokens.LineIcon, tint = DueNorthTheme.colors.homeIcon)
        }
        ArrowMenu(
            items = shortcuts.map { s -> ArrowMenuItem(s.ref.key, s.label) { ShortcutPicture(s) } } + settingsBubble,
            onOpen = { index, _ ->
                when (val s = shortcuts.getOrNull(index)) {
                    null -> openSettings() // past the music is the settings bubble
                    is MusicShortcut.SongItem -> playSong(s, library) { songs, start -> container.musicPlayer.play(songs, start) }
                    else -> open(s)
                }
            },
            options = { index, onDismiss ->
                val s = shortcuts[index]
                ContextMenu(
                    title = s.label,
                    items = listOfNotNull(
                        ContextMenuItem("move earlier") { quickAccess.moveEarlier(s.ref) }.takeIf { index > 0 },
                        ContextMenuItem("remove from quick access") { quickAccess.remove(s.ref) },
                    ),
                    onDismiss = onDismiss,
                )
            },
        )
    }
}

/** A song from quick access plays from its album, starting at that song. */
private fun playSong(item: MusicShortcut.SongItem, library: MusicLibrary?, play: (List<Song>, Int) -> Unit) {
    val album = library?.album(MusicLibrary.albumId(item.song.albumArtist, item.song.album))
    val songs = album?.songs ?: listOf(item.song)
    play(songs, songs.indexOfFirst { it.id == item.song.id }.coerceAtLeast(0))
}

/**
 * Inside the bubble: the cover, filling the circle (albums, songs, and an
 * artist's first album), or the playlist line icon.
 */
@Composable
private fun ShortcutPicture(item: MusicShortcut) {
    val art = item.artworkKey
    if (art == null) {
        LineIcon(MusicIcons.Playlist, contentDescription = null, size = ArrowMenuTokens.LineIcon, tint = DueNorthTheme.colors.homeIcon)
    } else {
        AlbumArt(artworkKey = art, title = item.label, modifier = Modifier.size(ArrowMenuTokens.Bubble))
    }
}

/**
 * "add to quick access" / "remove from quick access" for a music menu, in
 * music only mode. null otherwise: on the normal home screen quick access
 * holds apps, so the word would mean something else there.
 */
@Composable
fun musicQuickAccessItem(ref: MusicShortcutRef): ContextMenuItem? {
    val container = appContainer()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    if (settings?.musicOnly != true) return null
    val quickAccess = container.musicQuickAccess
    // Read the list here so the word is right the moment the menu opens.
    val shortcuts by quickAccess.shortcuts.collectAsStateWithLifecycle()
    return when {
        shortcuts.any { it.ref == ref } -> ContextMenuItem("remove from quick access") { quickAccess.remove(ref) }
        quickAccess.isFull -> ContextMenuItem("quick access is full", enabled = false) { }
        else -> ContextMenuItem("add to quick access") { quickAccess.add(ref) }
    }
}
