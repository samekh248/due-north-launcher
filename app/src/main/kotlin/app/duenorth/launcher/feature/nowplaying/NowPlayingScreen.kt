package app.duenorth.launcher.feature.nowplaying

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.core.designsystem.byline
import app.duenorth.launcher.core.designsystem.components.BottomStrip
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.components.belowHeader
import app.duenorth.launcher.core.designsystem.components.fadingEdges
import app.duenorth.launcher.core.designsystem.coverSide
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.nowPlayingSong
import app.duenorth.launcher.core.designsystem.pivot
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.formatTrackTime
import app.duenorth.launcher.data.music.playback.PlayerState
import app.duenorth.launcher.data.music.playback.RepeatMode
import app.duenorth.launcher.data.status.NowPlaying
import app.duenorth.launcher.feature.music.PivotHeaders
import app.duenorth.launcher.feature.music.PlayPauseButton
import app.duenorth.launcher.feature.music.QueueList
import app.duenorth.launcher.feature.music.SwitchWord
import app.duenorth.launcher.feature.music.openMusicApp
import app.duenorth.launcher.feature.music.pixelTickMs
import app.duenorth.launcher.feature.music.rememberLivePosition
import app.duenorth.launcher.feature.music.tabular
import kotlinx.coroutines.launch

/**
 * Now playing. Two modes:
 *
 *  • Due North's own player: the cover and player below.
 *  • Another music app is playing: a simple remote (title + controls), read
 *    through notification access, as before.
 *
 *   ┌──────────────────────────┐   ← the very top of the screen
 *   │                          │     the whole cover, edge to edge (WholeCover.kt).
 *   │          cover           │     Swipe it to skip, whichever page is below
 *   │                          │
 *   ━━━━━━●━━━━━━━━━━━━━━━━━━━━━     its bottom edge is the seek bar
 *   1:32                   -2:33
 *   now playing  up next  ly… (←)  ← pivots: swipe below, or tap a word
 *   northern lights                ← page 1: the player
 *   harbor & pine · from the road
 *   playing · 2 of 12              ← accent: data
 *        ⏮     ( ⏸ )     ⏭
 *   shuffle off   repeat all
 *
 *   page 2: up next (the queue) · page 3: lyrics, in the same place under the cover
 *
 * Behind the glass is the playing cover too, so the page takes its colours (DueNorthApp).
 */
@Composable
fun NowPlayingScreen(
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
        showsOwnPlayer(own, shown, container.nowPlaying::isOwn) -> FullPlayer(own, onOpenAlbum, onOpenArtist, modifier)
        other != null -> RemotePlayer(other, modifier.belowHeader())
        else -> NothingPlaying(onOpenLibrary, modifier.belowHeader())
    }
}

/**
 * Does now playing show our own player (with its cover), rather than another app's
 * song or "nothing playing"? Ours wins while it plays; paused, it steps aside for
 * another app. The shell asks too: the back arrow sits under the cover (DueNorthApp).
 */
internal fun showsOwnPlayer(own: PlayerState, shown: NowPlaying?, isOwn: (NowPlaying?) -> Boolean): Boolean =
    own.current != null && (own.playWhenReady || shown == null || isOwn(shown))

/** Now playing's pivots, in order. */
private enum class PlayerPivot(val label: String) { Player("now playing"), UpNext("up next"), Lyrics("lyrics") }

@Composable
private fun FullPlayer(
    state: PlayerState,
    onOpenAlbum: (albumId: String, title: String, artist: String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier,
) {
    val song = state.current ?: return
    val player = appContainer().musicPlayer
    val entrance = rememberEntrance()
    val fullMotion = DueNorthTheme.motion.fullMotion
    val scope = rememberCoroutineScope()
    val pivots = PlayerPivot.entries
    // rememberPagerState is saved, so a trip to the album and back keeps the page.
    val pager = rememberPagerState { pivots.size }
    val pagePadding = Modifier.padding(horizontal = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset)

    val oneHanded = DueNorthTheme.hand.oneHanded

    // One-handed: shuffle and repeat move down beside the arrow, in thumb's reach.
    if (oneHanded) BottomStrip { Switches(state) }

    Column(modifier.fillMaxSize()) {
        CoverAndSeekBar(state, song, Modifier.fillMaxWidth())
        PivotHeaders(
            pager = pager,
            labels = pivots.map { it.label },
            style = DueNorthTheme.type.pivot,
            gap = MusicLayout.PivotGap,
            rowHeight = MusicLayout.PlayerPivotRowHeight,
            // Two-handed: the arrow is at the end of this line, so the words dissolve before it.
            modifier = (if (oneHanded) Modifier else Modifier.absolutePadding(right = ArrowSpace).fadingRightEdge(MusicLayout.PivotFade))
                .entrance(entrance, 0),
        ) { page ->
            scope.launch { if (fullMotion) pager.animateScrollToPage(page) else pager.scrollToPage(page) }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().weight(1f).entrance(entrance, 1),
            // The pages next door are ready ahead of time, so a swipe never waits.
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top,
        ) { page ->
            when (pivots[page]) {
                PlayerPivot.Player -> PlayerPage(state, song, onOpenAlbum, onOpenArtist, Modifier.fillMaxSize())
                PlayerPivot.UpNext -> QueueList(Modifier.fillMaxSize().fadingEdges())
                PlayerPivot.Lyrics -> LyricsPanel(song, state, onSeek = player::seekTo, modifier = Modifier.fillMaxSize().fadingEdges().then(pagePadding))
            }
        }
    }
}

/** Room for the arrow at the end of the pivots' line. */
private val ArrowSpace = DueNorthLayout.ArrowEnd + DueNorthLayout.ArrowCircle + MusicLayout.ArtTextGap

/** Dissolves the last [width] before the right edge (the arrow stays on the right even when text runs the other way). */
private fun Modifier.fadingRightEdge(width: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - width.toPx(), endX = size.width),
                blendMode = BlendMode.DstIn,
            )
        }

/**
 * The cover, with the seek bar on its bottom edge and the times just under it:
 *
 *   │        cover         │
 *   ━━━━━●━━━━━━━━━━━━━━━━━━  ← the bar is centred on the cover's edge, full width
 *   1:32               -2:36
 *                             ↕ CoverToPivots, from the cover to the pivots
 */
@Composable
private fun CoverAndSeekBar(state: PlayerState, song: Song, modifier: Modifier) {
    val player = appContainer().musicPlayer
    val side = coverSide()
    Box(modifier.height(side + MusicLayout.CoverToPivots)) {
        WholeCover(
            song = song,
            previous = state.previous,
            next = state.next,
            queuePosition = state.queuePosition,
            side = side,
            onNext = player::next,
            onPrevious = player::previousSong,
            modifier = Modifier.align(Alignment.TopCenter), // narrower than the screen only on wide ones
        )
        StatusBarScrim()
        // Time always runs left to right, even when the layout is mirrored.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Scrubber(state, onSeek = player::seekTo, modifier = Modifier.padding(top = side - MusicLayout.ScrubTouchHeight / 2))
        }
    }
}

/**
 * Keeps the clock and battery readable on any cover: the theme's background colour,
 * fading out just below them. The icons are light on dark and dark on light, so it always contrasts.
 */
@Composable
private fun StatusBarScrim() {
    val color = DueNorthTheme.colors.background.copy(alpha = MusicLayout.CoverScrimAlpha)
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        Modifier
            .fillMaxWidth()
            .height(statusBar * MusicLayout.CoverScrimReach)
            .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)))),
    )
}

/**
 * The player page, under the pivots: title, artist, status, buttons and
 * (two-handed) switches.
 *
 * Skipping, the title moves the same way as the cover but only part of the
 * distance ([MusicMotion.TitleTrail]): the cover is "nearer", so it travels
 * further. That difference is the parallax.
 */
@Composable
private fun PlayerPage(
    state: PlayerState,
    song: Song,
    onOpenAlbum: (albumId: String, title: String, artist: String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier,
) {
    val player = appContainer().musicPlayer
    // Mirrored for the right hand, the cover moves the other way, and the title goes with it.
    val mirror = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val trailPx = with(LocalDensity.current) { MusicMotion.TitleTrail.roundToPx() } * mirror

    // Scrolls only if it must (very large text, a small phone); normally it all fits.
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset)
            .padding(top = MusicLayout.PivotsToMeta, bottom = MusicLayout.NowPlayingBottom),
    ) {
        SongDetails(state, song, trailPx, onOpenAlbum, onOpenArtist)
        Spacer(Modifier.height(MusicLayout.NowPlayingControlsGap))
        Controls(
            playing = state.playWhenReady,
            onPrevious = player::previous,
            onPlayPause = player::togglePlayPause,
            onNext = player::next,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!DueNorthTheme.hand.oneHanded) {
            Spacer(Modifier.height(MusicLayout.NowPlayingSwitchesGap))
            Switches(state)
        }
    }
}

/**
 * Title (up to two lines), "artist · album" and the status line. It keeps the
 * height of a two-line title, so the buttons stay under your thumb as songs change.
 */
@Composable
private fun SongDetails(
    state: PlayerState,
    song: Song,
    trailPx: Int,
    onOpenAlbum: (albumId: String, title: String, artist: String) -> Unit,
    onOpenArtist: (String) -> Unit,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    Column(Modifier.fillMaxWidth().heightIn(min = MusicLayout.NowPlayingMetaHeight)) {
        AnimatedContent(
            targetState = song to state.queuePosition,
            contentKey = { it.first.id },
            transitionSpec = {
                if (!fullMotion) {
                    fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS))
                } else {
                    val dir = if (targetState.second >= initialState.second) 1 else -1
                    (slideInHorizontally(tween(MusicMotion.ART_SWAP_MS, easing = DueNorthMotion.EaseOutExpo)) { trailPx * dir } + fadeIn(tween(MusicMotion.ART_SWAP_MS))) togetherWith
                        (slideOutHorizontally(tween(MusicMotion.ART_SWAP_MS)) { -trailPx * dir } + fadeOut(tween(DueNorthMotion.FADE_OUT_MS)))
                }
            },
            label = "songTitle",
        ) { (s, _) ->
            Column {
                Text(
                    text = s.title.lowercase(),
                    style = type.nowPlayingSong,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(MusicLayout.NowPlayingTitleGap))
                // "artist · from album": tap the artist's name for the artist, the rest for the album.
                // It reads left to right in right-handed mode too (it still hugs the right edge).
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row {
                        Text(
                            text = s.artist.lowercase(),
                            style = type.byline,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable(onClickLabel = "open artist", role = Role.Button) { onOpenArtist(s.artist) },
                        )
                        Text(
                            text = " · ${s.album.lowercase()}",
                            style = type.byline,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable(onClickLabel = "open album", role = Role.Button) {
                                    onOpenAlbum(MusicLibrary.albumId(s.albumArtist, s.album), s.album, s.albumArtist)
                                },
                        )
                    }
                }
            }
        }
        Text(
            text = state.problem ?: "${if (state.playWhenReady) "playing" else "paused"} · ${state.queuePosition} of ${state.queueSize}",
            style = type.status.tabular(),
            color = colors.accentText,
        )
    }
}

/** "shuffle off   repeat all": tap a word to change it. */
@Composable
private fun Switches(state: PlayerState) {
    val player = appContainer().musicPlayer
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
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
    }
}

/**
 * The position bar. Tap or drag anywhere on it to seek; while dragging the
 * bar follows your finger and the seek happens when you let go.
 *
 * It runs edge to edge, where Android listens for its back swipe. systemGestureExclusion
 * asks Android to leave this strip to us, so grabbing the dot at the start of a song seeks.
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
                .systemGestureExclusion()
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
                    drawLine(colors.text.copy(alpha = MusicLayout.ScrubTrackAlpha), Offset(0f, y), Offset(size.width, y), track)
                    drawLine(colors.accent, Offset(0f, y), Offset(size.width * fraction, y), track)
                    // At either end the dot stops at the screen's edge instead of half leaving it.
                    val radius = MusicLayout.ScrubThumb.toPx() / 2
                    drawCircle(colors.text, radius, center = Offset((size.width * fraction).coerceIn(radius, size.width - radius), y))
                },
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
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
