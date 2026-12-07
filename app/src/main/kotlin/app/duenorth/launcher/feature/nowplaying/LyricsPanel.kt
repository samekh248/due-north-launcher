package app.duenorth.launcher.feature.nowplaying

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.online.Lyrics
import app.duenorth.launcher.data.music.online.LyricsResult
import app.duenorth.launcher.data.music.playback.PlayerState
import app.duenorth.launcher.feature.music.rememberLivePosition

/**
 * Lyrics, in place of the album art (now playing › lyrics on).
 *
 *   and the harbor lights went out        ← sung already: dim
 *   northern lights over the bay          ← being sung: bright
 *   and i'm almost home                   ← still to come: dim
 *
 * Synced lyrics follow the song by themselves and scroll to keep the
 * current line in view; tap a line to jump there. If you scroll yourself,
 * following pauses until you let go. Unsynced lyrics are just text.
 */
@Composable
internal fun LyricsPanel(song: Song, state: PlayerState, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val repository = appContainer().lyrics
    // Read from disk if saved, otherwise looked up once. Re-runs when the song changes.
    val result by produceState<LyricsResult?>(initialValue = null, song.id) {
        value = null // a new song: show "looking…" rather than the last song's words
        value = repository.lyrics(song)
    }

    Box(modifier, contentAlignment = Alignment.CenterStart) {
        when (val r = result) {
            null -> LyricsNote("looking for lyrics…")
            is LyricsResult.Found -> LyricsList(r.lyrics, state, onSeek)
            LyricsResult.Instrumental -> LyricsNote("instrumental. no words to this one.")
            LyricsResult.NotFound -> LyricsNote("no lyrics found for this song.")
            LyricsResult.Offline -> LyricsNote("lyrics need a connection the first time. after that they're saved on the phone.")
            LyricsResult.SwitchedOff -> LyricsNote("lyrics look-ups are off. switch them on in settings › music.")
        }
    }
}

@Composable
private fun LyricsList(lyrics: Lyrics, state: PlayerState, onSeek: (Long) -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    val list = rememberLazyListState()
    val position by rememberLivePosition(state, smooth = false)
    // derivedStateOf: the position changes twice a second, but this screen
    // only recomposes when the *line* changes.
    val current by remember(lyrics) { derivedStateOf { lyrics.lineAt(position) } }
    val focusOffset = with(LocalDensity.current) { MusicLayout.LyricFocusOffset.roundToPx() }

    LaunchedEffect(current, lyrics) {
        if (!lyrics.synced || current < 0 || list.isScrollInProgress) return@LaunchedEffect
        // Keep the sung line a little below the top, so you can read what's next.
        if (fullMotion) list.animateScrollToItem(current, -focusOffset) else list.scrollToItem(current, -focusOffset)
    }

    LazyColumn(state = list, contentPadding = PaddingValues(vertical = MusicLayout.LyricFocusOffset)) {
        itemsIndexed(lyrics.lines) { index, line ->
            val isCurrent = index == current
            val color by animateColorAsState(
                targetValue = when {
                    !lyrics.synced -> colors.text
                    isCurrent -> colors.text
                    else -> colors.textSecondary
                },
                animationSpec = tween(if (fullMotion) DueNorthMotion.CROSSFADE_MS else 0),
                label = "lyricColor",
            )
            Text(
                text = line.text.lowercase().ifEmpty { "♪" },
                style = type.itemName,
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (lyrics.synced) {
                            Modifier.clickable(onClickLabel = "play from this line", role = Role.Button) { onSeek(line.timeMs) }
                        } else {
                            Modifier
                        },
                    )
                    .padding(vertical = MusicLayout.LyricGap / 2),
            )
        }
        item(key = "source") {
            Text("lyrics from lrclib.net", style = type.status, color = colors.textSecondary, modifier = Modifier.padding(top = MusicLayout.LyricGap))
        }
    }
}

@Composable
private fun LyricsNote(text: String) {
    Text(text, style = DueNorthTheme.type.itemNameSmall, color = DueNorthTheme.colors.textSecondary)
}
