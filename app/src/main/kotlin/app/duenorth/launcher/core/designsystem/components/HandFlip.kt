package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.data.settings.Hand
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * Switching thumbs, right ↔ left, as one sweep across the screen:
 *
 *   right hand                 switching                  left hand
 *   ┌──────────────┐          ┌──────────────┐          ┌──────────────┐
 *   │        music │          │     ‹‹ (fade)│          │ music        │
 *   │     settings │   ──▶    │              │   ──▶    │ settings     │
 *   │ ·tap tap· (→)│          │      ‹‹(→)   │          │ (→)          │
 *   └──────────────┘          └──────────────┘          └──────────────┘
 *
 * The settings value changes the instant you double-tap (optimistic UI), but
 * the shell doesn't jump to it. Instead it keeps drawing [HandFlipState.shownHand]
 * (the side you can *see*) and walks it over to the new value:
 *
 *   1. rows slide a little toward the new side and fade out    (110 ms)
 *   2. while invisible, shownHand flips: rows jump to the other edge
 *   3. rows keep sliding the same way into place and fade in   (280 ms)
 *   … meanwhile the arrow glides along the bottom the whole way (420 ms)
 *
 * Turning one-handed on or off (from settings) isn't a side switch, so that
 * still changes at once, as before.
 */

/** Drives the right ↔ left animation. The shell owns one; see [flipTo]. */
@Stable
internal class HandFlipState(initial: Hand) {
    /** The hand the layout is drawn for right now. Lags the setting during a flip. */
    var shownHand by mutableStateOf(initial)
        private set

    /** Where the one-handed arrow is: 0 = bottom left corner, 1 = bottom right. */
    val arrowSide = Animatable(sideOf(initial))

    /** Opacity of everything that mirrors (rows, title, ghost word…). */
    val contentAlpha = Animatable(1f)

    /** Sideways nudge for the same, in pixels (negative is left). */
    val contentShiftPx = Animatable(0f)

    /**
     * Animates from whatever is on screen now to [target]. Called again
     * mid-flip (a quick second double-tap), it simply turns around from
     * wherever things are: Animatable picks up from its current value.
     */
    suspend fun flipTo(target: Hand, fullMotion: Boolean, shiftPx: Float) {
        // On ↔ off isn't a side switch: change at once.
        if (!target.oneHanded || !shownHand.oneHanded) {
            shownHand = target
            arrowSide.snapTo(sideOf(target))
            contentAlpha.snapTo(1f)
            contentShiftPx.snapTo(0f)
            return
        }
        // Which way things travel on screen: toward the new thumb.
        val toward = if (target == Hand.Left) -1f else 1f

        // coroutineScope waits for every animation launched inside it, and
        // cancels them all if a newer flip starts (LaunchedEffect restarts).
        coroutineScope {
            if (fullMotion) {
                launch {
                    arrowSide.animateTo(
                        sideOf(target),
                        tween(DueNorthMotion.HAND_FLIP_ARROW_MS, easing = DueNorthMotion.EaseOutExpo),
                    )
                }
            }
            if (shownHand != target) {
                // 1. Out: slip toward the new side and fade.
                coroutineScope {
                    launch { contentAlpha.animateTo(0f, tween(DueNorthMotion.HAND_FLIP_OUT_MS)) }
                    if (fullMotion) {
                        launch { contentShiftPx.animateTo(toward * shiftPx, tween(DueNorthMotion.HAND_FLIP_OUT_MS)) }
                    }
                }
                // 2. Invisible now: mirror the layout. The rows land on the other
                // edge, so start them a little short of it (on the old side of it).
                shownHand = target
                if (!fullMotion) arrowSide.snapTo(sideOf(target)) // reduce motion: no glide
                contentShiftPx.snapTo(if (fullMotion) -toward * shiftPx else 0f)
            }
            // 3. In: finish the slide and fade up.
            launch { contentAlpha.animateTo(1f, tween(DueNorthMotion.HAND_FLIP_IN_MS)) }
            launch {
                contentShiftPx.animateTo(0f, tween(DueNorthMotion.HAND_FLIP_IN_MS, easing = DueNorthMotion.EaseOutExpo))
            }
        }
    }

    private companion object {
        fun sideOf(hand: Hand): Float = if (hand == Hand.Left) 0f else 1f
    }
}

/**
 * The empty lane beside the one-handed arrow on home. Double-tap it to switch
 * to the other thumb:
 *
 *   │ settings                   │
 *   │                            │
 *   │ ·····double-tap here··· (→)│  ← level with the arrow, edge to just short of it
 *   └────────────────────────────┘
 *
 * Only a double-tap does anything, so a stray single tap is harmless (it
 * did nothing here before either). It stops short of the arrow, so the
 * arrow's own taps never reach it. TalkBack users get it as a button
 * ("switch to left hand"), since TalkBack's double-tap means "activate".
 */
@Composable
internal fun SwitchHandLane(hand: Hand, onSwitchHand: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    // pointerInput below starts once and keeps running, so it reads the
    // newest callback through this instead of capturing the first one.
    val latest by rememberUpdatedState(onSwitchHand)
    val switchHand = {
        // The same light tick as picking a choice in settings.
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        latest()
    }
    val besideArrow = DueNorthLayout.ArrowEnd + DueNorthLayout.ArrowCircle +
        (DueNorthLayout.TapTarget - DueNorthLayout.ArrowCircle) / 2 + DueNorthLayout.IconGap
    val label = "switch to ${hand.otherHand.label} hand"
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.navigationBars.add(
                    WindowInsets(bottom = DueNorthLayout.ArrowBottom - (DueNorthLayout.TapTarget - DueNorthLayout.ArrowCircle) / 2),
                ),
            ),
        contentAlignment = Alignment.BottomStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(DueNorthLayout.TapTarget)
                // Absolute: the arrow is on the screen's right (right hand) or left (left hand).
                .absolutePadding(
                    left = if (hand == Hand.Left) besideArrow else 0.dp,
                    right = if (hand == Hand.Left) 0.dp else besideArrow,
                )
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick(label = label) { switchHand(); true }
                }
                // detectTapGestures with only onDoubleTap: single taps are ignored,
                // a second tap within Android's double-tap timeout fires it.
                .pointerInput(haptics) { detectTapGestures(onDoubleTap = { switchHand() }) },
        )
    }
}
