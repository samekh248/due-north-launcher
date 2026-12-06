package app.duenorth.launcher.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons

/*
 * Home's music row while something plays:
 *
 *   ┌──┐ music               |◁  ▶  ▷|
 *   └──┘ northern lights · the band
 *   art  (status line, as before)  small controls
 *
 * When nothing plays it's an ordinary row with the music icon. The art
 * cross-fades in over the icon and the controls unfold from the end.
 */

/** The row's leading slot: album art while playing (if the song has a cover), else the music icon. */
@Composable
fun MusicRowLeading(showPlayer: Boolean, art: ImageBitmap?) {
    AnimatedContent(
        targetState = if (showPlayer) art else null,
        transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) },
        contentAlignment = Alignment.Center,
        label = "musicLeading",
    ) { image ->
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null, // decorative: the status line names the song
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(DueNorthLayout.HomeArt)
                    .clip(RoundedCornerShape(DueNorthLayout.HomeArt * ART_CORNER_FRACTION)),
            )
        } else {
            LineIcon(DueNorthIcons.Music, contentDescription = null)
        }
    }
}

/** Previous, play/pause and next, unfolding from the row's end while music plays. */
@Composable
fun MusicRowControls(
    showPlayer: Boolean,
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val haptics = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = showPlayer,
        enter = if (fullMotion) fadeIn() + expandHorizontally(expandFrom = Alignment.End) else fadeIn(),
        exit = if (fullMotion) fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End) else fadeOut(),
    ) {
        // Back, play, next, left to right, even when the layout is mirrored for the right hand.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiniButton(label = "previous", onClick = onPrevious) {
                    LineIcon(DueNorthIcons.Previous, contentDescription = null, size = DueNorthLayout.MiniGlyph)
                }
                MiniButton(
                    label = if (isPlaying) "pause" else "play",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onPlayPause()
                    },
                ) {
                    LineIcon(
                        if (isPlaying) DueNorthIcons.Pause else DueNorthIcons.Play,
                        contentDescription = null,
                        size = DueNorthLayout.MiniGlyph,
                    )
                }
                MiniButton(label = "next", onClick = onNext) {
                    LineIcon(DueNorthIcons.Next, contentDescription = null, size = DueNorthLayout.MiniGlyph)
                }
            }
        }
    }
}

@Composable
private fun MiniButton(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(DueNorthLayout.MiniControl)
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/** Same gentle rounding as the music player's covers. */
private const val ART_CORNER_FRACTION = 0.08f
