package app.duenorth.launcher.feature.nowplaying

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.feature.music.AlbumArt
import app.duenorth.launcher.feature.music.sharedArt
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The queue as a row of record covers. The playing one is whole, the next one
 * peeks in from the edge, the previous one waits just off screen:
 *
 *          │ ┌───────────┐ ┌───│
 *   (prev) │ │  playing  │ │ next      swipe the shelf, or tap the next cover
 *          │ └───────────┘ └───│
 *   slot −1        0          1
 *
 * Where each cover sits is one sum: (slot + slide) × one step along the shelf.
 * `slide` is 0 at rest. Your finger changes it, and so does a new song:
 *
 *   before        slide 0      [A] B       A playing, B in slot 1
 *   B starts      slide 1       A [B]      now B is slot 0, so sliding by +1 draws
 *                                          it exactly where it already was...
 *   then          slide → 0    [B] C       ...and it glides into place
 *
 * So a swipe, ⏭, the notification and the end of a song all move the shelf the
 * same way, and letting go mid-swipe carries on from under your finger.
 *
 * In right-handed mode the shelf mirrors like everything else: the playing cover
 * hugs the right edge and the next one peeks in from the left.
 */
@Composable
internal fun RecordShelf(
    song: Song,
    previous: Song?,
    next: Song?,
    queuePosition: Int,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // +1: the next cover is to the right. −1: mirrored, it's to the left.
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f

    // A new song gets a new `slide`, already set to where its cover is on screen right
    // now. Doing it here (not in an effect, which runs after drawing) avoids a one-frame jump.
    val last = remember { LastShown() }
    val slide = remember(song.id) {
        val moved = shelfShift(last.songId, last.queuePosition, queuePosition, previous?.id, next?.id)
        val underFinger = Snapshot.withoutReadObservation { last.slide?.value ?: 0f }
        ShelfSlide(if (fullMotion) moved + underFinger else 0f)
    }
    SideEffect {
        last.songId = song.id
        last.queuePosition = queuePosition
        last.slide = slide
    }
    LaunchedEffect(slide) { slide.settle(this) }

    // Clipped to its page: the peeking cover reaches past the edge, and up next is right there.
    BoxWithConstraints(modifier.clipToBounds()) {
        val side = minOf(maxWidth * MusicLayout.ShelfCoverFraction, maxHeight)
        val stepPx = with(LocalDensity.current) { (side + MusicLayout.ShelfCoverGap).toPx() }
        val flickPx = with(LocalDensity.current) { MusicMotion.ShelfFlick.toPx() }

        val drag = rememberDraggableState { delta ->
            val steps = delta / stepPx * direction
            // Pulling towards a side with no cover: the shelf gives a little, then springs back.
            val open = if (slide.value + steps < 0f) next != null else previous != null
            slide.dragBy(if (open) steps else steps * MusicMotion.SHELF_RESISTANCE)
        }
        Box(
            Modifier
                .fillMaxSize()
                .draggable(
                    state = drag,
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val flick = velocity * direction
                        val past = MusicMotion.SHELF_SKIP_FRACTION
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
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .padding(start = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset)
                    // sharedArt: grows out of the mini player's cover (SharedArt.kt).
                    .sharedArt()
                    .size(side),
            ) {
                val covers = listOfNotNull(0 to song, next?.let { 1 to it }, previous?.let { -1 to it })
                    // Two songs on repeat: the same song is both next and previous. Show it as next.
                    .distinctBy { (_, cover) -> cover.id }
                covers.forEach { (slot, cover) ->
                    // Keyed by song, so a cover keeps its loaded picture as it moves along.
                    // Reduce motion: keyed by place instead, so each place cross-fades.
                    key(if (fullMotion) cover.id else slot) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    // Read only while drawing: sliding never recomposes.
                                    val offset = slot + slide.value
                                    val away = abs(offset).coerceAtMost(1f)
                                    translationX = offset * stepPx * direction
                                    alpha = 1f - away * (1f - MusicLayout.ShelfRestAlpha)
                                    val scale = 1f - away * (1f - MusicLayout.ShelfRestScale)
                                    scaleX = scale
                                    scaleY = scale
                                    // Shrinks towards its start edge, so the gap beside the playing cover stays even.
                                    transformOrigin = TransformOrigin(if (direction > 0) 0f else 1f, 0.5f)
                                }
                                .then(
                                    if (slot == 1) {
                                        Modifier.clickable(onClickLabel = "play the next song", role = Role.Button, onClick = onNext)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            if (fullMotion) {
                                ShelfCover(cover)
                            } else {
                                Crossfade(cover, animationSpec = tween(DueNorthMotion.CROSSFADE_MS), label = "cover") { ShelfCover(it) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfCover(song: Song) {
    AlbumArt(
        artworkKey = song.artworkKey,
        title = song.album,
        large = true,
        rounded = false,
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * How far the shelf has moved, in covers. A drag changes it at once, with no coroutine
 * in between: a quick flick can start and end within one frame, and where it ended
 * decides whether to skip, so that number must never lag behind the finger.
 */
private class ShelfSlide(start: Float) {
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

/** What the shelf showed last time, to know which way a new song came from. A plain holder: changing it redraws nothing. */
private class LastShown {
    var songId: String? = null
    var queuePosition = 0
    var slide: ShelfSlide? = null
}

/**
 * How many places along the shelf a new song's cover starts from: +1 when we moved
 * forward (it was the next cover), −1 when we moved back, 0 when nothing was showing.
 *
 * The song we left tells us: it's now the previous one, or the next one. That also
 * gets repeat right, where going from the last song to the first is a step forward.
 * Jumps further along the queue go by position.
 */
internal fun shelfShift(leftId: String?, leftPosition: Int, position: Int, previousId: String?, nextId: String?): Int = when {
    leftId == null -> 0
    leftId == previousId && leftId != nextId -> 1
    leftId == nextId && leftId != previousId -> -1
    position >= leftPosition -> 1
    else -> -1
}
