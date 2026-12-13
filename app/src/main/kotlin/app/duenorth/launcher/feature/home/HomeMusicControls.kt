package app.duenorth.launcher.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.ambientFrameRate
import app.duenorth.launcher.core.designsystem.Waveform
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import kotlin.math.PI
import kotlin.math.sin

/*
 * Home's music row while something plays:
 *
 *   ▌▐▌▐▌ music               |◁  ▶  ▷|
 *         northern lights · the band
 *   bars  (status line, as before)  small controls
 *
 * When nothing plays it's an ordinary row with the music icon. The bars
 * cross-fade in over the icon and the controls unfold from the end.
 * Tapping the row while the player shows opens now playing directly.
 */

/** The row's leading slot: the bouncing bars while the player shows, else the music icon. */
@Composable
fun MusicRowLeading(showPlayer: Boolean, isPlaying: Boolean) {
    AnimatedContent(
        targetState = showPlayer,
        transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) },
        contentAlignment = Alignment.Center,
        label = "musicLeading",
    ) { player ->
        if (player) {
            WaveformBars(isPlaying, Modifier.size(DueNorthLayout.IconSize))
        } else {
            LineIcon(DueNorthIcons.Music, contentDescription = null, tint = DueNorthTheme.colors.homeIcon)
        }
    }
}

/**
 * Vertical bars that bounce while music plays, in the accent colour (it's
 * data: "something is playing"). It doesn't listen to the audio (that would
 * need the microphone permission); each bar just moves on its own sine wave.
 *
 * Performance: the bounce is read only inside drawBehind, so each frame is
 * a redraw of five rectangles, never a recomposition. Paused, with reduce
 * motion or in battery saver, the bars glide to a still, low skyline.
 */
@Composable
private fun WaveformBars(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val accent = DueNorthTheme.colors.accent
    val animate = isPlaying && DueNorthTheme.motion.ambientMotion
    // 0 → 1 over one loop, repeating. Only runs while we animate.
    val phase = if (animate) {
        rememberInfiniteTransition(label = "waveform").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(Waveform.LOOP_MS, easing = LinearEasing)),
            label = "waveformPhase",
        )
    } else {
        null
    }
    // 1 while bouncing, 0 when still: blends between the two so play/pause eases.
    val liveness by animateFloatAsState(
        targetValue = if (animate) 1f else 0f,
        animationSpec = tween(DueNorthMotion.ROW_RISE_MS),
        label = "waveformLiveness",
    )
    Box(
        modifier
            .ambientFrameRate(animate) // endless bounce: ~60 frames a second is plenty (FrameRate.kt)
            .clearAndSetSemantics { } // decorative: the status line says what's playing
            .drawBehind {
                val barWidth = Waveform.BarWidth.toPx()
                val gap = (size.width - barWidth * Waveform.BARS) / (Waveform.BARS - 1)
                val t = phase?.value ?: 0f
                for (i in 0 until Waveform.BARS) {
                    val live = 0.5f + 0.5f * sin(2f * PI.toFloat() * (t * BAR_SPEEDS[i] + BAR_OFFSETS[i]))
                    val fraction = REST_HEIGHTS[i] + (live - REST_HEIGHTS[i]) * liveness
                    val h = size.height * fraction.coerceIn(Waveform.MIN_FRACTION, 1f)
                    val outer = i == 0 || i == Waveform.BARS - 1
                    drawRoundRect(
                        color = if (outer) accent.copy(alpha = accent.alpha * Waveform.OUTER_ALPHA) else accent,
                        topLeft = Offset(i * (barWidth + gap), (size.height - h) / 2),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2),
                    )
                }
            },
    )
}

/** How many bounces each bar does per loop (whole numbers keep the loop seamless). */
private val BAR_SPEEDS = floatArrayOf(1f, 2f, 3f, 2f, 1f)
/** Where in its bounce each bar starts, so they move out of step. */
private val BAR_OFFSETS = floatArrayOf(0f, 0.35f, 0.1f, 0.6f, 0.8f)
/** The still skyline when paused. */
private val REST_HEIGHTS = floatArrayOf(0.25f, 0.45f, 0.35f, 0.55f, 0.3f)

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

