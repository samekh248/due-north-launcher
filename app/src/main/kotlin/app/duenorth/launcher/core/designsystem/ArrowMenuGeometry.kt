package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/*
 * Where the arrow's shortcut bubbles go, and which one your thumb is on.
 * Plain maths, no Android or Compose UI, so it's unit-tested on the JVM
 * (see ArrowMenuGeometryTest). Everything is in pixels.
 *
 * Angles follow the screen: 0° points right, and because y grows downward,
 * 90° points DOWN and 270° points up.
 *
 *              270° (up)
 *                 │
 *   180° ─────── (→) ─────── 0°
 *                 │
 *               90° (down)
 *
 * The bubbles are spread evenly along an arc. If they'd overlap, the arc
 * grows (a bigger radius) instead of the bubbles shrinking:
 *
 *   chord between neighbours = 2 · r · sin(step / 2)   must be ≥ bubble + gap
 *   so  r = (bubble + gap) / (2 · sin(step / 2))
 */

/** Which arc to use: depends on where the arrow sits (settings › accessibility › one-handed). */
enum class ArcSide {
    /** Two-handed: the arrow is at the top right, so the arc opens down and to the left. */
    TopRight,
    /** Right thumb: the arrow is in the bottom right corner, so a quarter circle up and to the left. */
    BottomRight,
    /** Left thumb: the mirror image, up and to the right. */
    BottomLeft,
}

object ArrowMenuGeometry {

    /**
     * Centres of [count] bubbles around [center], slot 1 first (the one
     * nearest your thumb). [minRadius] is the radius when they fit easily.
     */
    fun centers(count: Int, center: Offset, side: ArcSide, bubble: Float, gap: Float, minRadius: Float): List<Offset> {
        if (count <= 0) return emptyList()
        val (start, end) = when (side) {
            ArcSide.TopRight -> ArrowMenuTokens.ARC_START to ArrowMenuTokens.ARC_END
            ArcSide.BottomRight -> ArrowMenuTokens.CORNER_ARC_START to ArrowMenuTokens.CORNER_ARC_END
            // Mirror left ↔ right: an angle a becomes 180° − a. 180° (left) → 0° (right), 270° stays up.
            ArcSide.BottomLeft -> (180f - ArrowMenuTokens.CORNER_ARC_START) to (180f - ArrowMenuTokens.CORNER_ARC_END)
        }
        val step = if (count == 1) 0f else (end - start) / (count - 1)
        val radius = radiusFor(abs(step), bubble, gap, minRadius)
        return List(count) { i ->
            val radians = (start + step * i) * PI / 180.0
            Offset(center.x + (radius * cos(radians)).toFloat(), center.y + (radius * sin(radians)).toFloat())
        }
    }

    /** The smallest radius at least [minRadius] where bubbles [step] degrees apart don't touch. */
    fun radiusFor(step: Float, bubble: Float, gap: Float, minRadius: Float): Float {
        if (step <= 0f) return minRadius
        val halfStep = step / 2 * PI / 180.0
        return max(minRadius, ((bubble + gap) / (2 * sin(halfStep))).toFloat())
    }

    /**
     * The bubble your thumb is on: the nearest one whose centre is within
     * [reach] (bubble radius + a little slack). Null when you're between
     * bubbles, or back over the arrow (within [cancelZone] of [center]).
     *
     * [current] is the bubble already picked, and [stick] how hard it holds on
     * (hysteresis). Without it, a thumb resting near the line between two
     * bubbles flickers between them: the highlight, the name and the haptic
     * tick all jitter. With it, the pick only moves when the other bubble is
     * clearly nearer, and it stays put while you cross the small gap between
     * bubbles.
     *
     *          stick                     stick
     *   ( A )<──────>|  between  |<──────>( B )
     *    stays A until B is nearer by more than [stick]
     */
    fun pick(
        finger: Offset,
        center: Offset,
        centers: List<Offset>,
        reach: Float,
        cancelZone: Float,
        current: Int? = null,
        stick: Float = 0f,
    ): Int? {
        if (distance(finger, center) < cancelZone) return null
        var best: Int? = null
        var bestDistance = Float.MAX_VALUE
        centers.forEachIndexed { i, c ->
            val d = distance(finger, c)
            if (d <= reach && d < bestDistance) {
                best = i
                bestDistance = d
            }
        }
        val held = current?.let { centers.getOrNull(it) } ?: return best
        val heldDistance = distance(finger, held)
        // Too far from the picked bubble (even with the slack): let it go.
        if (heldDistance > reach + stick) return best
        // Still near it: keep it, unless another one is clearly nearer.
        return if (best != null && best != current && bestDistance + stick < heldDistance) best else current
    }

    fun distance(a: Offset, b: Offset): Float = hypot(a.x - b.x, a.y - b.y)
}
