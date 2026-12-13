package app.duenorth.launcher.feature.nowplaying

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.core.designsystem.byline
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.nowPlayingSong
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.formatTrackTime
import app.duenorth.launcher.data.music.playback.PlayerState
import app.duenorth.launcher.data.music.playback.RepeatMode
import app.duenorth.launcher.data.status.NowPlaying
import app.duenorth.launcher.feature.music.AlbumArt
import app.duenorth.launcher.feature.music.PlayPauseButton
import app.duenorth.launcher.feature.music.SwitchWord
import app.duenorth.launcher.feature.music.openMusicApp
import app.duenorth.launcher.feature.music.pixelTickMs
import app.duenorth.launcher.feature.music.rememberLivePosition
import app.duenorth.launcher.feature.music.sharedArt
import app.duenorth.launcher.feature.music.tabular
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Now playing. Two modes:
 *
 *  • Due North's own player: the full screen below.
 *  • Another music app is playing: a simple remote (title + controls), read
 *    through notification access, as before.
 *
 *   from the long road                ← tap for the album
 *   ┌──────────────────┐
 *   │       art        │              ← swipe sideways to skip
 *   └──────────────────┘
 *   northern lights                   ← 34sp
 *   harbor & pine                     ← tap for the artist
 *   playing · 2 of 12                 ← accent: data
 *   ━━━━━━━●──────────  1:32  -2:33
 *        ⏮     ( ⏸ )     ⏭
 *   shuffle off   repeat all
 *   UP NEXT  gravel and gold        ⌃  ← tap for the queue
 *
 * The artist's name drifts slowly behind it all as the shell's ghost word.
 */
@Composable
fun NowPlayingScreen(
    onOpenQueue: () -> Unit,
    onOpenAlbum: (albumId: String, title: String, artist: String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = appContainer()
    val own by container.musicPlayer.state.collectAsStateWithLifecycle()
    val shown by container.nowPlaying.nowPlaying.collectAsStateWithLifecycle()

    val other = shown?.takeIf { !container.nowPlaying.isOwn(it) }
    when {
        other != null && !(own.current != null && own.playWhenReady) -> RemotePlayer(other, modifier)
        own.current != null -> FullPlayer(own, onOpenQueue, onOpenAlbum, onOpenArtist, modifier)
        else -> NothingPlaying(onOpenLibrary, modifier)
    }
}

@Composable
private fun FullPlayer(
    state: PlayerState,
    onOpenQueue: () -> Unit,
    onOpenAlbum: (String, String, String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier,
) {
    val song = state.current ?: return
    val player = appContainer().musicPlayer
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()
    // Lyrics take the art's place while on. Saved, so it survives rotation.
    var showLyrics by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset)
            .padding(top = DueNorthLayout.ContentPaddingTop, bottom = MusicLayout.NowPlayingBottom),
        // One-handed: everything gathers at the bottom, within thumb reach.
        verticalArrangement = if (DueNorthTheme.hand.oneHanded) Arrangement.Bottom else Arrangement.Top,
    ) {
        Text(
            text = "from ${song.album.lowercase()}",
            style = type.status,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .entrance(entrance, 0)
                .clickable(onClickLabel = "open album", role = Role.Button) {
                    onOpenAlbum(MusicLibrary.albumId(song.albumArtist, song.album), song.album, song.albumArtist)
                },
        )
        Spacer(Modifier.height(MusicLayout.NowPlayingAlbumGap))
        Box(
            Modifier
                .weight(1f, fill = false)
                .aspectRatio(1f)
                .entrance(entrance, 1),
        ) {
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) },
                label = "artOrLyrics",
            ) { lyrics ->
                if (lyrics) {
                    LyricsPanel(song, state, onSeek = player::seekTo, modifier = Modifier.fillMaxSize())
                } else {
                    SwipeableArt(
                        song = song,
                        queuePosition = state.queuePosition,
                        onNext = player::next,
                        onPrevious = player::previous,
                        // sharedArt: grows out of the mini player's cover (SharedArt.kt).
                        modifier = Modifier.sharedArt().fillMaxSize(),
                    )
                }
            }
        }
        Spacer(Modifier.height(MusicLayout.NowPlayingArtGap))
        Column(Modifier.entrance(entrance, 2)) {
            AnimatedContent(
                targetState = song.title.lowercase(),
                transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) },
                label = "songTitle",
            ) { title ->
                Text(title, style = type.nowPlayingSong, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = song.artist.lowercase(),
                style = type.byline,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClickLabel = "open artist", role = Role.Button) { onOpenArtist(song.artist) },
            )
            Text(
                text = state.problem ?: "${if (state.playWhenReady) "playing" else "paused"} · ${state.queuePosition} of ${state.queueSize}",
                style = type.status.tabular(),
                color = colors.accentText,
            )
        }
        Spacer(Modifier.height(MusicLayout.NowPlayingScrubberGap))
        Scrubber(state, onSeek = player::seekTo, modifier = Modifier.entrance(entrance, 3))
        Spacer(Modifier.height(MusicLayout.NowPlayingControlsGap))
        Controls(
            playing = state.playWhenReady,
            onPrevious = player::previous,
            onPlayPause = player::togglePlayPause,
            onNext = player::next,
            modifier = Modifier.fillMaxWidth().entrance(entrance, 4),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).entrance(entrance, 5),
            horizontalArrangement = Arrangement.spacedBy(MusicLayout.SwitchRowGap),
        ) {
            SwitchWord("shuffle", if (state.shuffle) "on" else "off", on = state.shuffle, onClick = player::toggleShuffle)
            SwitchWord(
                name = "repeat",
                value = when (state.repeat) {
                    RepeatMode.Off -> "off"
                    RepeatMode.All -> "all"
                    RepeatMode.One -> "one"
                },
                on = state.repeat != RepeatMode.Off,
                onClick = player::cycleRepeat,
            )
            SwitchWord("lyrics", if (showLyrics) "on" else "off", on = showLyrics, onClick = { showLyrics = !showLyrics })
        }
        UpNextPeek(state.upNext.firstOrNull()?.song, onOpenQueue, Modifier.entrance(entrance, 6))
    }
}

/**
 * The album art. Drag it sideways to skip: past 1/4 of its width it lets go
 * and the next (or previous) song's art slides in from that side. The swap
 * direction follows the queue, so tapping ⏭ slides the same way.
 */
@Composable
private fun SwipeableArt(song: Song, queuePosition: Int, onNext: () -> Unit, onPrevious: () -> Unit, modifier: Modifier) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val haptics = LocalHapticFeedback.current
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .pointerInput(Unit) {
                val threshold = size.width / 4f
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = drag.value
                        when {
                            dx < -threshold -> { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate); onNext() }
                            dx > threshold -> { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate); onPrevious() }
                        }
                        scope.launch { drag.animateTo(0f, tween(MusicMotion.ART_SWAP_MS, easing = DueNorthMotion.EaseOutExpo)) }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f) } },
                ) { change, dx ->
                    change.consume()
                    scope.launch { drag.snapTo(drag.value + dx) }
                }
            }
            .graphicsLayer {
                // The art follows the finger, fading a little as it goes.
                translationX = drag.value
                alpha = 1f - (abs(drag.value) / size.width).coerceIn(0f, 0.5f)
            },
    ) {
        AnimatedContent(
            targetState = song to queuePosition,
            contentKey = { it.first.id },
            transitionSpec = {
                if (!fullMotion) {
                    fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
                } else {
                    val forward = targetState.second >= initialState.second
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(MusicMotion.ART_SWAP_MS, easing = DueNorthMotion.EaseOutExpo)) { it * dir / 3 } + fadeIn(tween(MusicMotion.ART_SWAP_MS))) togetherWith
                        (slideOutHorizontally(tween(MusicMotion.ART_SWAP_MS)) { -it * dir / 3 } + fadeOut(tween(DueNorthMotion.FADE_OUT_MS)))
                }
            },
            label = "art",
        ) { (s, _) ->
            AlbumArt(s.artworkKey, s.album, Modifier.fillMaxSize(), large = true)
        }
    }
}

/**
 * The position bar. Tap or drag anywhere on it to seek; while dragging the
 * bar follows your finger and the seek happens when you let go.
 */
@Composable
private fun Scrubber(state: PlayerState, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    // The bar only needs a new position when the dot would move a whole
    // pixel, so the tick follows the bar's width and the song's length
    // (pixelTickMs) instead of redrawing every frame.
    var barWidthPx by remember { mutableIntStateOf(0) }
    val live by rememberLivePosition(state, tickMs = pixelTickMs(state.durationMs, barWidthPx))
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1)
    val fraction = (dragFraction ?: (live.toFloat() / duration)).coerceIn(0f, 1f)
    val shown = (fraction * duration).toLong()

    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(MusicLayout.ScrubTouchHeight)
                .onSizeChanged { barWidthPx = it.width }
                .pointerInput(duration) {
                    detectTapGestures { pos -> onSeek((pos.x / size.width * duration).toLong()) }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragFraction = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragFraction?.let { onSeek((it * duration).toLong()) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        onSeek((target * duration).toLong())
                        true
                    }
                }
                .drawBehind {
                    val y = size.height / 2
                    val track = MusicLayout.ScrubTrack.toPx()
                    drawLine(colors.text.copy(alpha = MusicLayout.FaintAlpha), Offset(0f, y), Offset(size.width, y), track)
                    drawLine(colors.accent, Offset(0f, y), Offset(size.width * fraction, y), track)
                    drawCircle(colors.text, radius = MusicLayout.ScrubThumb.toPx() / 2, center = Offset(size.width * fraction, y))
                },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTrackTime(shown), style = DueNorthTheme.type.status.tabular(), color = colors.textSecondary)
            Text("-" + formatTrackTime(duration - shown), style = DueNorthTheme.type.status.tabular(), color = colors.textSecondary)
        }
    }
}

@Composable
private fun Controls(playing: Boolean, onPrevious: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit, modifier: Modifier) {
    // Previous · play · next always read left to right, even when the layout is mirrored.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(MusicLayout.ControlsGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlButton(DueNorthIcons.Previous, "previous", onPrevious)
            PlayPauseButton(playing, onPlayPause, size = MusicLayout.PlayButtonLarge, glyph = MusicLayout.PlayGlyph)
            ControlButton(DueNorthIcons.Next, "next", onNext)
        }
    }
}

/** Flat 60dp button, no ring (only play gets the ring). */
@Composable
private fun ControlButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(DueNorthLayout.TapTarget)
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, contentDescription = label, size = MusicLayout.ControlGlyph)
    }
}

/** "UP NEXT  gravel and gold · harbor & pine  ⌃". Tap for the whole queue. */
@Composable
private fun UpNextPeek(next: Song?, onOpenQueue: () -> Unit, modifier: Modifier) {
    val colors = DueNorthTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MusicLayout.PeekHeight)
            .clickable(onClickLabel = "open the queue", role = Role.Button, onClick = onOpenQueue),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MusicLayout.PeekGap),
    ) {
        Text("UP NEXT", style = DueNorthTheme.type.label, color = colors.textSecondary)
        Text(
            text = next?.let { "${it.title} · ${it.artist}".lowercase() } ?: "nothing · end of the queue",
            style = DueNorthTheme.type.status,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        LineIcon(DueNorthIcons.ArrowRight, contentDescription = null, size = MusicLayout.PeekGlyph, modifier = Modifier.rotate(-90f))
    }
}

@Composable
private fun NothingPlaying(onOpenLibrary: () -> Unit, modifier: Modifier) {
    val entrance = rememberEntrance()
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = DueNorthLayout.ContentPadding, vertical = DueNorthLayout.ContentPaddingTop),
        verticalArrangement = if (DueNorthTheme.hand.oneHanded) Arrangement.Bottom else Arrangement.Top,
    ) {
        Text(
            "nothing playing",
            style = DueNorthTheme.type.nowPlayingTitle,
            color = DueNorthTheme.colors.text,
            modifier = Modifier.padding(horizontal = DueNorthLayout.RowInset).entrance(entrance, 0),
        )
        ListRow(name = "your music", compact = true, onClick = onOpenLibrary, modifier = Modifier.entrance(entrance, 1))
    }
}

// ── Another app is playing: a simple remote ────────────────────────────────

/**
 * What's playing in another music app, with previous / play-pause / next.
 * Play-pause flips instantly (optimistic) and the app confirms a moment later.
 */
@Composable
private fun RemotePlayer(track: NowPlaying, modifier: Modifier) {
    val repository = appContainer().nowPlaying
    val context = LocalContext.current
    val colors = DueNorthTheme.colors
    val entrance = rememberEntrance()
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset, vertical = DueNorthLayout.ContentPaddingTop),
        verticalArrangement = Arrangement.spacedBy(
            DueNorthLayout.StackGap,
            if (DueNorthTheme.hand.oneHanded) Alignment.Bottom else Alignment.Top,
        ),
    ) {
        Column(Modifier.entrance(entrance, 0)) {
            val subtitle = listOfNotNull(track.artist, track.album).joinToString(" · ").lowercase()
            if (subtitle.isNotEmpty()) {
                Text(subtitle, style = DueNorthTheme.type.status, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            AnimatedContent(
                targetState = track.title.lowercase(),
                transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
                label = "trackTitle",
            ) { title ->
                Text(title, style = DueNorthTheme.type.nowPlayingTitle, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(if (track.isPlaying) "playing in another app" else "paused in another app", style = DueNorthTheme.type.status, color = colors.accentText)
        }
        Controls(
            playing = track.isPlaying,
            onPrevious = repository::skipPrevious,
            onPlayPause = repository::togglePlayPause,
            onNext = repository::skipNext,
            modifier = Modifier.entrance(entrance, 1),
        )
        ListRow(name = "open that app", compact = true, onClick = { openMusicApp(context) }, modifier = Modifier.entrance(entrance, 2))
    }
}
