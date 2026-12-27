package app.duenorth.launcher.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.switchWordSmall
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.formatTrackTime
import app.duenorth.launcher.data.music.playback.PlayerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/*
 * Small building blocks shared by every music screen.
 */

// ── Album art ───────────────────────────────────────────────────────────────

/**
 * Album art as a rounded square. Until the picture loads (or if the album
 * has none) it shows a faint square with the album's initials, like the
 * mockups, and the picture fades in over it when ready.
 *
 * Loading happens off the main thread in [app.duenorth.launcher.data.music.artwork.ArtworkLoader];
 * a picture already in its memory cache shows on the very first frame.
 */
@Composable
fun AlbumArt(
    artworkKey: String,
    title: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    /** false: square corners, for art that runs edge to edge (now playing's panorama). */
    rounded: Boolean = true,
) {
    val loader = appContainer().artwork
    val colors = DueNorthTheme.colors
    BoxWithConstraints(modifier) {
        val side = minOf(maxWidth, maxHeight)
        val px = with(LocalDensity.current) { (if (large) side.coerceAtLeast(MusicLayout.LargeArtMinDecode) else side).roundToPx() }
        val shape = if (rounded) RoundedCornerShape(side * MusicLayout.ArtCornerFraction) else RectangleShape
        val picture by produceState<ImageBitmap?>(
            initialValue = loader.cached(artworkKey, px)?.asImageBitmap(),
            key1 = artworkKey,
            key2 = px,
        ) {
            // A new song in the same spot (mini player, now playing): produceState keeps
            // its old value when the keys change, so start over from this song's picture,
            // or the last song's cover would stay up.
            value = loader.cached(artworkKey, px)?.asImageBitmap()
            if (value == null && artworkKey.isNotEmpty()) value = loader.loadPatiently(artworkKey, px)?.asImageBitmap()
        }
        Box(
            Modifier
                .size(side)
                .clip(shape)
                .background(colors.text.copy(alpha = MusicLayout.PlaceholderAlpha))
                .clearAndSetSemantics { }, // decorative: the title next to it says what it is
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(
                text = monogram(title),
                style = DueNorthTheme.type.ghost.copy(fontSize = (side.value * 0.55f).sp, lineHeight = (side.value * 0.55f).sp),
                color = colors.text.copy(alpha = MusicLayout.FaintAlpha),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = side * 0.06f),
            )
            val image = picture
            if (image != null) {
                // Fade in once, from 0 → 1. A cached picture skips the fade.
                val alpha = remember(image) { Animatable(if (loader.cached(artworkKey, px) != null) 1f else 0f) }
                LaunchedEffect(image) { alpha.animateTo(1f, tween(DueNorthMotion.CROSSFADE_MS)) }
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value },
                )
            }
        }
    }
}

/** "the long road" → "tl". */
private fun monogram(title: String): String =
    title.lowercase().removePrefix("the ").split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }

// ── Rows ────────────────────────────────────────────────────────────────────

/**
 * A song in a list:
 *
 *   (art or 12)  northern lights            4:05
 *                harbor & pine   ← secondary, or "playing" in the accent
 */
@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = song.artist.lowercase(),
    leadingNumber: Int? = null,
    showArt: Boolean = false,
    trailing: String? = null,
    /** Press and hold: the song's menu (play next, add to playlist…). */
    onLongClick: (() -> Unit)? = null,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.CompactRowMinHeight)
            .combinedClickable(
                onClickLabel = "play",
                role = Role.Button,
                onLongClickLabel = "more options",
                onLongClick = onLongClick?.let { open -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); open() } },
                onClick = onClick,
            )
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.RowPaddingVertical / 2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MusicLayout.SongRowGap),
    ) {
        when {
            showArt -> AlbumArt(song.artworkKey, song.album, Modifier.size(MusicLayout.ArtTiny))
            leadingNumber != null -> Box(Modifier.width(MusicLayout.TrackNumberWidth), contentAlignment = Alignment.Center) {
                if (isCurrent) {
                    LineIcon(MusicIcons.Playing, contentDescription = "playing", size = MusicLayout.PlayingGlyph, tint = colors.accentText)
                } else {
                    Text(leadingNumber.toString(), style = type.status.tabular(), color = colors.textSecondary)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(song.title.lowercase(), style = type.itemNameSmall, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when {
                isCurrent && leadingNumber == null -> Text("playing", style = type.status, color = colors.accentText)
                detail != null -> Text(detail, style = type.status, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) Text(trailing, style = type.status.tabular(), color = colors.textSecondary)
    }
}

/**
 * The outlined letter that heads each A–Z section. Tapping it opens the jump
 * grid, so you can get from "a" to "s" in two taps.
 */
@Composable
fun LetterTile(letter: Char, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    Box(
        modifier
            .padding(start = DueNorthLayout.RowInset, top = MusicLayout.LetterTileTop, bottom = MusicLayout.LetterTileBottom)
            .size(MusicLayout.LetterTile)
            .clip(RoundedCornerShape(MusicLayout.LetterTileRadius))
            .border(MusicLayout.LetterTileStroke, colors.text, RoundedCornerShape(MusicLayout.LetterTileRadius))
            .clickable(onClickLabel = "jump to a letter", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter.toString(), style = DueNorthTheme.type.itemNameSmall, color = colors.text)
    }
}

/**
 * An action as a word with an icon ("shuffle", "queue"). With [ringed] it
 * gets the circled arrow's 2dp outline: that's the main action on a screen.
 */
@Composable
fun ActionWord(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, ringed: Boolean = false) {
    val colors = DueNorthTheme.colors
    Row(
        modifier
            .heightIn(min = MusicLayout.ActionHeight)
            .clip(RoundedCornerShape(MusicLayout.ActionRadius))
            .then(if (ringed) Modifier.border(DueNorthLayout.ArrowStroke, colors.text, RoundedCornerShape(MusicLayout.ActionRadius)) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = if (ringed) MusicLayout.ActionPaddingStart else MusicLayout.ActionPaddingBare,
                end = if (ringed) MusicLayout.ActionPaddingEnd else MusicLayout.ActionPaddingBare,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MusicLayout.ActionGap),
    ) {
        LineIcon(icon, contentDescription = null, size = if (ringed) MusicLayout.ActionGlyphRinged else MusicLayout.ActionGlyph)
        Text(label, style = DueNorthTheme.type.itemNameSmall, color = colors.text)
    }
}

/**
 * "shuffle on", "repeat all": a word switch, like settings. The value is
 * data, so "on"-type values are in the accent and "off" is secondary.
 */
@Composable
fun SwitchWord(name: String, value: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    // "shuffle off", never "off shuffle", when right-handed mode mirrors the layout.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier
                .heightIn(min = MusicLayout.ActionHeight)
                .clickable(onClickLabel = "change $name", role = Role.Switch, onClick = onClick)
                .padding(horizontal = MusicLayout.ActionPaddingBare),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MusicLayout.SwitchWordGap),
        ) {
            Text(name, style = DueNorthTheme.type.switchWordSmall, color = colors.text)
            Text(value, style = DueNorthTheme.type.switchWordSmall, color = if (on) colors.accentText else colors.textSecondary)
        }
    }
}

/** A round play / pause button with the 2dp ring. The icon flips the instant you tap (optimistic). */
@Composable
fun PlayPauseButton(playing: Boolean, onClick: () -> Unit, size: Dp, glyph: Dp, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val colors = DueNorthTheme.colors
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .border(DueNorthLayout.ArrowStroke, colors.text, CircleShape)
            .clickable(onClickLabel = if (playing) "pause" else "play", role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(if (playing) DueNorthIcons.Pause else DueNorthIcons.Play, contentDescription = if (playing) "pause" else "play", size = glyph)
    }
}

// ── Live position ───────────────────────────────────────────────────────────

/**
 * The playback position, ticking while music plays. It's worked out from the
 * last reading ([PlayerState.livePositionMs]) rather than asking the player,
 * so it's cheap. It ticks every [tickMs] (twice a second by default, for the
 * "1:32" labels); nothing ticks while paused.
 *
 * Each tick waits for the next frame before it changes the value, so the
 * update lands exactly when the screen redraws (no half-frame stutter).
 */
@Composable
fun rememberLivePosition(state: PlayerState, tickMs: Long = POSITION_TICK_MS): State<Long> =
    produceState(state.livePositionMs(), state, tickMs) {
        value = state.livePositionMs()
        while (state.isPlaying && isActive) {
            delay(tickMs)
            androidx.compose.runtime.withFrameMillis { }
            value = state.livePositionMs()
        }
    }

/** The "1:32" labels only change once a second: ticking twice keeps them on time. */
const val POSITION_TICK_MS = 500L

/**
 * How often a progress bar [widthPx] wide needs a new position so it moves
 * one pixel at a time: no faster, because a tick that moves nothing still
 * costs a recomposition and a frame.
 *
 *   4-minute song, 1,000 px bar → a pixel every 240 ms → ~4 updates a second
 *   (ticking every frame would be 120 a second, for the same picture)
 *
 * Clamped to one frame at the fast end (very short songs or very wide bars)
 * and to [POSITION_TICK_MS] at the slow end.
 */
fun pixelTickMs(durationMs: Long, widthPx: Int): Long {
    if (durationMs <= 0 || widthPx <= 0) return POSITION_TICK_MS
    return (durationMs / widthPx).coerceIn(MIN_TICK_MS, POSITION_TICK_MS)
}

/** About one frame at 60 Hz. */
private const val MIN_TICK_MS = 16L

/** "playing · 1:32 / 4:05". */
fun miniStatus(state: PlayerState, positionMs: Long): String =
    "${if (state.playWhenReady) "playing" else "paused"} · ${formatTrackTime(positionMs)} / ${formatTrackTime(state.durationMs)}"

/** Inter with fixed-width digits, so ticking times don't jiggle. */
fun androidx.compose.ui.text.TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

// ── Mini player ─────────────────────────────────────────────────────────────

/**
 * The strip at the bottom of every music screen while something is loaded:
 *
 *   ──────────────── (accent hairline: progress)
 *   [art]  northern lights               ( ▶ )
 *          playing · 1:32 / 4:05
 *
 * Tap it for now playing. It rises in when the first song starts.
 */
@Composable
fun MiniPlayer(state: PlayerState, onOpen: () -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val song = state.current
    val fullMotion = DueNorthTheme.motion.fullMotion
    AnimatedVisibility(
        visible = song != null,
        modifier = modifier,
        enter = fadeIn(tween(MusicMotion.MINI_PLAYER_MS)) +
            (if (fullMotion) slideInVertically(tween(MusicMotion.MINI_PLAYER_MS, easing = DueNorthMotion.EaseOutExpo)) { it / 2 } else fadeIn()),
        exit = fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) + (if (fullMotion) slideOutVertically { it / 2 } else fadeOut()),
    ) {
        if (song == null) return@AnimatedVisibility
        val colors = DueNorthTheme.colors
        val position by rememberLivePosition(state)
        Row(
            Modifier
                .fillMaxWidth()
                .height(MusicLayout.MiniPlayerHeight)
                .drawBehind {
                    // Progress hairline across the top: faint track, accent fill.
                    val y = MusicLayout.ProgressHairline.toPx() / 2
                    val stroke = MusicLayout.ProgressHairline.toPx()
                    drawLine(colors.text.copy(alpha = MusicLayout.FaintAlpha), Offset(0f, y), Offset(size.width, y), stroke)
                    val fraction = if (state.durationMs > 0) position.toFloat() / state.durationMs else 0f
                    drawLine(colors.accent, Offset(0f, y), Offset(size.width * fraction.coerceIn(0f, 1f), y), stroke)
                }
                .clickable(onClickLabel = "open now playing", role = Role.Button, onClick = onOpen)
                .padding(horizontal = DueNorthLayout.RowInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MusicLayout.ArtTextGap),
        ) {
            // sharedArt: this little cover grows into now playing's big one (SharedArt.kt).
            AlbumArt(song.artworkKey, song.album, Modifier.sharedArt().size(MusicLayout.ArtTiny))
            Column(Modifier.weight(1f)) {
                Text(song.title.lowercase(), style = DueNorthTheme.type.itemNameSmall, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(miniStatus(state, position), style = DueNorthTheme.type.status.tabular(), color = colors.accentText, maxLines = 1)
            }
            PlayPauseButton(state.playWhenReady, onToggle, size = MusicLayout.MiniPlayButton, glyph = DueNorthLayout.MiniGlyph)
        }
    }
}
