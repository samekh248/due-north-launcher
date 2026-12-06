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
 * Swipe left on home to pan over to all apps, the way the arrow points:
 *
 *   ┌──────────────┐  finger ◀──     ┌──────────────┐  let go      ┌──────────────┐
 *   │ phone        │                 │ phone ‹‹     │  past the    │ a            │
 *   │ messages     │  rows follow    │ messages ‹‹  │  line, or    │ alarms       │
 *   │ music     (→)│  your finger    │ music ‹‹  (→)│  flick  ──▶  │ b         (←)│
 *   └──────────────┘                 └──────────────┘              └──────────────┘
 *
 * While you drag, the rows move with your finger 1:1 and fade a little.
 * A light tick tells you when you've gone far enough. Let go past that line
 * (or flick quickly) and all apps pans in from the right; let go before it
 * and the rows spring back. Dragging right does nothing.
 *
 * Always leftward, in every hand mode: the arrow always points right, so
 * all apps is always "off to the right". Starting at the very screen edge
 * is Android's back gesture, so the swipe is for the middle of the screen.
 *
 * With reduce motion the rows don't slide, they only fade as you drag.
 */

/**
 * Makes this content follow a leftward swipe, and calls [onOpen] when the
 * swipe is long or fast enough. Vertical scrolling inside still works:
 * whichever direction your finger moves first wins (like a pager of lists).
 */
@Composable
fun Modifier.swipeLeftToOpen(onOpen: () -> Unit): Modifier {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val commitPx = with(density) { DueNorthMotion.SwipeOpenDistance.toPx() }
    val flingPx = with(density) { DueNorthMotion.SwipeOpenVelocity.toPx() }
    val latestOnOpen by rememberUpdatedState(onOpen)
    val scope = rememberCoroutineScope()

    // How far the content has been dragged, in pixels. Always ≤ 0 (left).
    var offset by remember { mutableFloatStateOf(0f) }
    // True once past the line (so the tick plays once per crossing).
    var armed by remember { mutableStateOf(false) }
    // The spring back, so a new drag can stop it and take over mid-way.
    var settle by remember { mutableStateOf<Job?>(null) }

    // Called with each little finger movement (in pixels, negative = left).
    val dragState = rememberDraggableState { delta ->
        offset = (offset + delta).coerceAtMost(0f)
        val past = -offset >= commitPx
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
                // Velocity is pixels per second; negative = flicked left.
                if (armed || velocity <= -flingPx) {
                    if (!armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    armed = false
                    // Leave the rows where they are: the screen change carries
                    // them on out to the left from here (see DueNorthApp).
                    latestOnOpen()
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
            val progress = (-offset / commitPx).coerceIn(0f, 1f)
            if (fullMotion) translationX = offset
            alpha = 1f - progress * (1f - DueNorthMotion.SWIPE_OPEN_MIN_ALPHA)
        }
}
