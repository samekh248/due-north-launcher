package app.duenorth.launcher.core.designsystem

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/*
 * Due North is one long panorama: home, with all apps (and settings) off to
 * its right, where the arrow points. Swiping pans along it:
 *
 *              swipe left ◀──                        ──▶ swipe right
 *   ┌──────────────┐         ┌──────────────┐         ┌──────────────┐
 *   │ phone        │  ────▶  │ a            │  ────▶  │ phone        │
 *   │ messages     │         │ alarms       │         │ messages     │
 *   │ music     (→)│         │ b         (←)│         │ music     (→)│
 *   └──────────────┘         └──────────────┘         └──────────────┘
 *        home                 all apps/settings             home
 *
 * While you drag, the screen moves with your finger 1:1 and fades a little.
 * A light tick tells you when you've gone far enough. Let go past that line
 * (or flick quickly) and it navigates; let go before it and the screen
 * springs back. Dragging the other way does nothing.
 *
 * The directions are the same in every hand mode, because the arrow always
 * points right. Starting at the very screen edge is Android's back gesture,
 * so these swipes are for the middle of the screen.
 *
 * With reduce motion the screen doesn't slide, it only fades as you drag.
 */

/** Which way your finger moves across the screen. */
enum class SwipeDirection(internal val sign: Float) {
    /** Finger moves right to left (home → all apps). */
    Left(-1f),
    /** Finger moves left to right (all apps or settings → home). */
    Right(1f),
}

/**
 * Makes this content follow a swipe [toward] one side, and calls [onNavigate]
 * when the swipe is long or fast enough. Vertical scrolling inside still
 * works: whichever direction your finger moves first wins (like a pager of
 * lists). Anything inside that scrolls sideways itself keeps its own swipes.
 */
@Composable
fun Modifier.swipeToNavigate(toward: SwipeDirection, onNavigate: () -> Unit): Modifier {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val commitPx = with(density) { DueNorthMotion.SwipeOpenDistance.toPx() }
    val flingPx = with(density) { DueNorthMotion.SwipeOpenVelocity.toPx() }
    val latestOnNavigate by rememberUpdatedState(onNavigate)
    val scope = rememberCoroutineScope()
    val sign = toward.sign

    // How far the content has been dragged, in pixels (negative = left).
    // Only ever toward [toward]; the other way is clamped to 0.
    var offset by remember { mutableFloatStateOf(0f) }
    // True once past the line (so the tick plays once per crossing).
    var armed by remember { mutableStateOf(false) }
    // The spring back, so a new drag can stop it and take over mid-way.
    var settle by remember { mutableStateOf<Job?>(null) }

    // Called with each little finger movement (in pixels, negative = left).
    val dragState = rememberDraggableState { delta ->
        // "distance" is how far toward [toward] we are: always ≥ 0.
        val distance = ((offset + delta) * sign).coerceAtLeast(0f)
        offset = distance * sign
        val past = distance >= commitPx
        if (past != armed) {
            armed = past
            if (past) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
    }

    return this
        .draggable(
            state = dragState,
            orientation = Orientation.Horizontal,
            onDragStarted = { settle?.cancel() },
            onDragStopped = { velocity ->
                // Velocity is pixels per second; the sign says which way it was flicked.
                val flicked = velocity * sign >= flingPx
                if (armed || flicked) {
                    if (!armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    armed = false
                    // Leave the content where it is: the screen change carries it
                    // on out the same way from here (see panTransition in DueNorthApp).
                    latestOnNavigate()
                } else {
                    settle = scope.launch {
                        animate(offset, 0f, initialVelocity = velocity, animationSpec = spring()) { value, _ ->
                            offset = value
                        }
                    }
                }
            },
        )
        // Read inside graphicsLayer: each frame of the drag only redraws.
        .graphicsLayer {
            val progress = (offset * sign / commitPx).coerceIn(0f, 1f)
            if (fullMotion) translationX = offset
            alpha = 1f - progress * (1f - DueNorthMotion.SWIPE_OPEN_MIN_ALPHA)
        }
}
