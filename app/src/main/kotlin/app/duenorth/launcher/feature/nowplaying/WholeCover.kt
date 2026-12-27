package app.duenorth.launcher.feature.nowplaying

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.feature.music.AlbumArt
import app.duenorth.launcher.feature.music.sharedArt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The playing cover, whole and square, with the previous and next ones waiting
 * just out of sight on either side:
 *
 *    ┌ ─ ─ ─ ─ ┬───────────┬ ─ ─ ─ ─ ┐
 *      (prev)  │  playing  │  (next)       swipe the cover to skip
 *    └ ─ ─ ─ ─ ┴───────────┴ ─ ─ ─ ─ ┘
 *   slot  −1         0          1
 *
 * Where each cover sits is one sum: (slot + slide) × the cover's width.
 * `slide` is 0 at rest. Your finger changes it, and so does a new song:
 *
 *   before        slide 0      [A] B       A playing, B in slot 1
 *   B starts      slide 1       A [B]      now B is slot 0, so sliding by +1 draws
 *                                          it exactly where it already was...
 *   then          slide → 0    [B] C       ...and it glides into place
 *
 * So a swipe, ⏭, the notification and the end of a song all move the covers the
 * same way, and letting go mid-swipe carries on from under your finger.
 *
 * In right-handed mode this mirrors like everything else: the next cover comes
 * in from the left.
 */
@Composable
internal fun WholeCover(
    song: Song,
    previous: Song?,
    next: Song?,
    queuePosition: Int,
    side: Dp,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // +1: the next cover is to the right. −1: mirrored, it's to the left.
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val sidePx = with(LocalDensity.current) { side.toPx() }
    val flickPx = with(LocalDensity.current) { MusicMotion.CoverFlick.toPx() }

    // A new song gets a new `slide`, already set to where its cover is on screen right
    // now. Doing it here (not in an effect, which runs after drawing) avoids a one-frame jump.
    val last = remember { LastShown() }
    val slide = remember(song.id) {
        val moved = coverShift(last.songId, last.queuePosition, queuePosition, previous?.id, next?.id)
        val underFinger = Snapshot.withoutReadObservation { last.slide?.value ?: 0f }
        CoverSlide(if (fullMotion) moved + underFinger else 0f)
    }
    SideEffect {
        last.songId = song.id
        last.queuePosition = queuePosition
        last.slide = slide
    }
    LaunchedEffect(slide) { slide.settle(this) }

    val drag = rememberDraggableState { delta ->
        val covers = delta / sidePx * direction
        // Pulling towards a side with no song: the cover gives a little, then springs back.
        val open = if (slide.value + covers < 0f) next != null else previous != null
        slide.dragBy(if (open) covers else covers * MusicMotion.COVER_RESISTANCE)
    }
    Box(
        modifier
            // sharedArt: grows out of the mini player's cover (SharedArt.kt).
            .sharedArt()
            .size(side)
            // The neighbours stay out of sight, also while the cover is flying in or out.
            .clipToBounds()
            .draggable(
                state = drag,
                orientation = Orientation.Horizontal,
                onDragStopped = { velocity ->
                    val flick = velocity * direction
                    val past = MusicMotion.COVER_SKIP_FRACTION
                    val toNext = next != null && slide.value < 0f && (slide.value < -past || flick < -flickPx)
                    val toPrevious = previous != null && slide.value > 0f && (slide.value > past || flick > flickPx)
                    if (toNext || toPrevious) {
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        if (toNext) onNext() else onPrevious()
                    }
                    // Springs back, unless a new song takes over with its own slide.
                    slide.settle(scope)
                },
            ),
    ) {
        if (!fullMotion) {
            Crossfade(song, animationSpec = tween(DueNorthMotion.CROSSFADE_MS), label = "cover") { Cover(it) }
            return@Box
        }
        listOfNotNull(0 to song, next?.let { 1 to it }, previous?.let { -1 to it })
            // Two songs on repeat: the same song is both next and previous. Show it as next.
            .distinctBy { (_, cover) -> cover.id }
            .forEach { (slot, cover) ->
                // Keyed by song, so a cover keeps its loaded picture as it moves along.
                key(cover.id) {
                    // slide is read only while drawing: sliding never recomposes.
                    Cover(cover, Modifier.graphicsLayer { translationX = (slot + slide.value) * size.width * direction })
                }
            }
    }
}

@Composable
private fun Cover(song: Song, modifier: Modifier = Modifier) {
    AlbumArt(
        artworkKey = song.artworkKey,
        title = song.album,
        large = true,
        rounded = false,
        modifier = modifier.fillMaxSize(),
    )
}

/**
 * How far the covers have moved, in cover widths. A drag changes it at once, with no coroutine
 * in between: a quick flick can start and end within one frame, and where it ended
 * decides whether to skip, so that number must never lag behind the finger.
 */
private class CoverSlide(start: Float) {
    var value by mutableFloatStateOf(start)
        private set
    private var settling: Job? = null

    /** The finger takes over: whatever was gliding stops where it is. */
    fun dragBy(steps: Float) {
        settling?.cancel()
        value += steps
    }

    /** Glides back to rest. */
    fun settle(scope: CoroutineScope) {
        settling?.cancel()
        settling = scope.launch {
            animate(value, 0f, animationSpec = tween(MusicMotion.ART_SWAP_MS, easing = DueNorthMotion.EaseOutExpo)) { now, _ -> value = now }
        }
    }
}

/** What was showing last time, to know which way a new song came from. A plain holder: changing it redraws nothing. */
private class LastShown {
    var songId: String? = null
    var queuePosition = 0
    var slide: CoverSlide? = null
}

/**
 * How many places along a new song's cover starts from: +1 when we moved
 * forward (it was the next cover), −1 when we moved back, 0 when nothing was showing.
 *
 * The song we left tells us: it's now the previous one, or the next one. That also
 * gets repeat right, where going from the last song to the first is a step forward.
 * Jumps further along the queue go by position.
 */
internal fun coverShift(leftId: String?, leftPosition: Int, position: Int, previousId: String?, nextId: String?): Int = when {
    leftId == null -> 0
    leftId == previousId && leftId != nextId -> 1
    leftId == nextId && leftId != previousId -> -1
    position >= leftPosition -> 1
    else -> -1
}
