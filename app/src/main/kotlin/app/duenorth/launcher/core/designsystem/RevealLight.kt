package app.duenorth.launcher.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * Reveal light: Fluent Design's "Reveal", adapted for touch (concept B).
 *
 * On Windows a soft light follows the mouse and lights up the edges of the
 * items near it. Phones have no hover, so here the light appears under your
 * finger while it's down, follows it as you drag, and fades out when you let go.
 *
 *          finger
 *            ●              ← one shared pointer position (RevealState)
 *   ╭────────┼─────────╮
 *   │ music  ░▒▓▒░     │    ← the row under the finger: faint fill + bright edge
 *   ╰──────░▒▓▒░───────╯
 *   ╭──────░▒▒░────────╮    ← neighbours within reach: only their edge lights up
 *   │ phone            │
 *   ╰──────────────────╯
 *
 * Two halves, like Haze's source/effect:
 *
 *   Modifier.revealSource(state)  on the shell's content area: watches touches
 *                                 (without consuming them, so taps and scrolls
 *                                 still work) and writes the pointer position.
 *   Modifier.revealLight()        on each row: reads that position in its draw
 *                                 phase and paints the light.
 *
 * Performance: the position and strength are Compose state read ONLY while
 * drawing, so a moving finger re-draws the rows near it and never re-composes
 * anything. Rows out of reach skip the drawing entirely.
 *
 * Reduce motion: the light no longer chases the finger. The touched row's edge
 * simply fades in and out evenly (a cross-fade). High contrast: no light at all.
 */

/** Shared between the touch watcher and every lit row. */
@Stable
class RevealState(
    /** The light's colour: the theme's text colour, so it stays neutral (never the accent). */
    val color: Color,
    /** false with reduce motion: the light stays put instead of following the finger. */
    val followFinger: Boolean,
    /** false in high contrast. */
    val enabled: Boolean,
) {
    /** Where the finger is, in window coordinates (Offset.Unspecified when no finger is down). */
    internal var pointer by mutableStateOf(Offset.Unspecified)

    /** 0 = no light, 1 = full light. Animated in and out. */
    internal val strength = Animatable(0f)

    internal var sourceCoordinates: LayoutCoordinates? = null
}

/** Provided by the shell. null (e.g. in previews) means rows draw no light. */
val LocalReveal = staticCompositionLocalOf<RevealState?> { null }

/**
 * Watches touches on this area and feeds them to [state]. Uses the *Initial*
 * pass and never consumes anything, so it only listens: the rows' clicks and
 * the list's scrolling behave exactly as before.
 */
fun Modifier.revealSource(state: RevealState): Modifier =
    if (!state.enabled) {
        this
    } else {
        this
            .onPlaced { state.sourceCoordinates = it }
            .pointerInput(state) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        state.pointer = toWindow(state, down.position)
                        launch { state.strength.animateTo(1f, tween(DueNorthMotion.REVEAL_IN_MS)) }
                        // Follow this finger until it lifts (or the gesture is cancelled).
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            if (state.followFinger) state.pointer = toWindow(state, change.position)
                        }
                        launch { state.strength.animateTo(0f, tween(DueNorthMotion.REVEAL_OUT_MS)) }
                    }
                }
            }
    }

private fun toWindow(state: RevealState, local: Offset): Offset =
    state.sourceCoordinates?.takeIf { it.isAttached }?.localToWindow(local) ?: local

/** Lights this row when a finger is on or near it (see the diagram at the top of this file). */
fun Modifier.revealLight(): Modifier = this then RevealLightElement

private object RevealLightElement : ModifierNodeElement<RevealLightNode>() {
    override fun create() = RevealLightNode()
    override fun update(node: RevealLightNode) = Unit
    override fun equals(other: Any?) = other === this
    override fun hashCode() = javaClass.hashCode()
}

/*
 * A Modifier.Node (the modern, allocation-light way to write a modifier):
 *  - LayoutAwareModifierNode tells it where the row is on screen,
 *  - CompositionLocalConsumerModifierNode lets it read LocalReveal,
 *  - DrawModifierNode lets it paint on top of the row.
 */
private class RevealLightNode :
    Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var coordinates: LayoutCoordinates? = null

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val state = currentValueOf(LocalReveal) ?: return
        val strength = state.strength.value // state read in draw → re-draws only
        val pointer = state.pointer
        val coords = coordinates
        if (!state.enabled || strength <= 0f || !pointer.isSpecified || coords == null || !coords.isAttached) return

        val local = coords.windowToLocal(pointer)
        val radius = DueNorthLayout.RevealRadius.toPx()
        // How far the finger is from the row's rectangle (0 when it's on the row).
        val dx = max(0f, max(-local.x, local.x - size.width))
        val dy = max(0f, max(-local.y, local.y - size.height))
        val distance = hypot(dx, dy)
        if (distance > radius) return // out of reach: nothing to draw

        val corner = CornerRadius(DueNorthLayout.RevealCorner.toPx())
        val inside = distance == 0f
        if (state.followFinger) {
            // The light is a soft circle centred on the finger.
            if (inside) {
                drawRoundRect(
                    brush = Brush.radialGradient(
                        listOf(state.color.copy(alpha = RevealFillAlpha * strength), Color.Transparent),
                        center = local,
                        radius = radius * 1.4f,
                    ),
                    cornerRadius = corner,
                )
            }
            drawRoundRect(
                brush = Brush.radialGradient(
                    listOf(state.color.copy(alpha = RevealEdgeAlpha * strength), Color.Transparent),
                    center = local,
                    radius = radius,
                ),
                cornerRadius = corner,
                style = Stroke(width = DueNorthLayout.RevealEdge.toPx()),
            )
        } else if (inside) {
            // Reduce motion: an even edge on the touched row only, faded in and out.
            drawRoundRect(
                color = state.color.copy(alpha = RevealEdgeAlpha * 0.6f * strength),
                cornerRadius = corner,
                style = Stroke(width = DueNorthLayout.RevealEdge.toPx()),
            )
        }
    }
}

/** Brightest point of the faint fill under the finger, and of the lit edge. */
private const val RevealFillAlpha = 0.10f
private const val RevealEdgeAlpha = 0.70f
