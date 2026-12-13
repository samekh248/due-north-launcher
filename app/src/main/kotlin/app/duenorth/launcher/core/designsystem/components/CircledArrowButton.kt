package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.duenorth.launcher.core.designsystem.ArrowMenuTokens
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons

/**
 * The 50dp circled arrow. Pointing right it opens all apps; when [pointsBack]
 * it rotates 180° (450 ms, ease-out-expo) and means "back".
 *
 * Because it lives in the persistent shell (not inside each screen), the same
 * button instance stays on screen across navigation, so the rotation animates
 * smoothly instead of the arrow popping.
 *
 * With a [menu] (home only), pressing and holding opens quick access
 * instead (ArrowMenu.kt); a quick tap still opens all apps.
 */
@Composable
fun CircledArrowButton(
    pointsBack: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    menu: ArrowMenu? = null,
    menuState: ArrowMenuState? = null,
) {
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    val rotation by animateFloatAsState(
        targetValue = if (pointsBack) 180f else 0f,
        animationSpec = if (fullMotion) {
            tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo)
        } else {
            snap()
        },
        label = "arrowRotation",
    )

    // While you hold, the arrow sinks a little, like a key pressed down.
    val holding = menuState?.phase == ArrowMenuState.Phase.Holding
    val sink by animateFloatAsState(
        targetValue = if (holding && fullMotion) ArrowMenuTokens.HOLD_ARROW_SCALE else 1f,
        animationSpec = tween(DueNorthMotion.ROW_PRESS_MS),
        label = "arrowSink",
    )
    val hasMenu = menu != null && menuState != null && menu.items.isNotEmpty()

    Box(
        modifier = modifier
            .size(DueNorthLayout.TapTarget) // tap target is larger than the 50dp circle
            .clip(CircleShape)
            .then(
                if (hasMenu) {
                    Modifier.tapOrHoldToPick(menu!!, menuState!!, contentDescription, onClick)
                } else {
                    Modifier.clickable(onClickLabel = contentDescription, role = Role.Button, onClick = onClick)
                },
            )
            .graphicsLayer { scaleX = sink; scaleY = sink },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(DueNorthLayout.ArrowCircle)
                .border(DueNorthLayout.ArrowStroke, colors.text, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(
                icon = DueNorthIcons.ArrowRight,
                contentDescription = contentDescription,
                size = DueNorthLayout.ArrowGlyph,
                // graphicsLayer reads `rotation` during drawing only: the
                // animation runs without recomposing anything. A key Compose
                // performance habit.
                modifier = Modifier.graphicsLayer { rotationZ = rotation },
            )
        }
    }
}

/*
 * One gesture, two meanings:
 *
 *   down ─┬─ up before the long-press time ──────────▶ tap: all apps
 *         ├─ slides off the arrow first ─────────────▶ nothing
 *         └─ still down at the long-press time ──────▶ shortcuts open
 *                └─ slide ▶ pick ─ up ▶ open the picked one (or nothing)
 *
 * Written with awaitEachGesture, Compose's low-level way to follow one
 * finger from down to up: each `await…` suspends until the next touch event.
 */
@Composable
private fun Modifier.tapOrHoldToPick(
    menu: ArrowMenu,
    state: ArrowMenuState,
    label: String,
    onTap: () -> Unit,
): Modifier {
    // pointerInput below starts once and keeps running, so it reads the
    // newest values through these instead of the ones from the first frame.
    val latestTap by rememberUpdatedState(onTap)
    val latestMenu by rememberUpdatedState(menu)
    val fullMotion by rememberUpdatedState(DueNorthTheme.motion.fullMotion)
    val haptics: HapticFeedback = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }

    return this
        // Where the arrow is on screen: the shortcuts arrange themselves around this.
        .onGloballyPositioned { coordinates ->
            val topLeft = coordinates.positionInWindow()
            state.arrowOrigin = topLeft
            state.arrowCenter = topLeft + Offset(coordinates.size.width / 2f, coordinates.size.height / 2f)
        }
        // The same press ripple a normal button shows.
        .indication(interactions, LocalIndication.current)
        // TalkBack can't hold and slide, so each shortcut is also an action on the arrow
        // ("actions available: open camera, open maps…").
        .semantics {
            role = Role.Button
            onClick(label) { latestTap(); true }
            customActions = menu.items
                .mapIndexed { i, item -> i to (item.actionLabel ?: "open ${item.label}") }
                .distinctBy { it.second } // several empty spots are one "add an app"
                .map { (i, name) -> CustomAccessibilityAction(name) { menu.onOpen(i, null); true } }
        }
        .pointerInput(state) {
            val holdMillis = viewConfiguration.longPressTimeoutMillis
            awaitEachGesture {
                val down = awaitFirstDown()
                // The menu is up and waiting for taps: a tap on the arrow just closes it.
                if (state.isResting) {
                    down.consume()
                    waitForUpOrCancellation()?.consume()
                    state.dismiss()
                    return@awaitEachGesture
                }
                val press = PressInteraction.Press(down.position)
                interactions.tryEmit(press)
                state.press(holdMillis)

                // Wait for the finger to lift, but no longer than the long-press time.
                var tapped = false
                val decided = withTimeoutOrNull(holdMillis) {
                    val up = waitForUpOrCancellation() // null: it slid off the arrow
                    if (up != null) {
                        up.consume()
                        tapped = true
                    }
                }
                if (decided != null) {
                    interactions.tryEmit(if (tapped) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                    state.cancelPress()
                    if (tapped) latestTap()
                    return@awaitEachGesture
                }

                // Still down: it's a hold. From here on this finger belongs to the menu,
                // even when it leaves the arrow (Compose keeps sending us its events).
                interactions.tryEmit(PressInteraction.Cancel(press))
                val current = latestMenu
                // Which bubbles have an options menu (settings doesn't).
                val hasOptions = current.items.map { current.options != null && it.hasOptions }
                state.open(current.items.size, fullMotion, haptics, hasOptions)
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) {
                        state.dismiss() // the system took the touch away
                        break
                    }
                    change.consume()
                    if (!change.pressed) {
                        state.release(current, haptics)
                        break
                    }
                    state.slide(change.position, haptics)
                }
            }
        }
}
