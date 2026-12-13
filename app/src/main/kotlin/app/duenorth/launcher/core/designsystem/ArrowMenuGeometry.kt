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
 * grows (a bigger radius) instead of the bubbles shrinking. More than six
 * and a second, wider ring opens behind the first (see [ArrowMenuGeometry.slot]):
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
     * Which ring a bubble sits on (0 = inner, 1 = outer) and its place along
     * that ring (0 = the end nearest your thumb).
     */
    data class Slot(val ring: Int, val position: Int)

    /**
     * Where item [index] of [count] goes. Up to [ArrowMenuTokens.RING_CAPACITY]
     * items make one ring, in order. Past that, a second ring opens:
     *
     *   items:  0 1 2 3 4 │ 5 6 … │ last
     *           inner 0-4 │ outer │ inner 5   ← the last item (settings) keeps
     *                                           its place at the inner ring's end
     *
     * so the first five and settings never move when you add a sixth app.
     */
    fun slot(index: Int, count: Int): Slot {
        val inner = ArrowMenuTokens.RING_CAPACITY
        if (count <= inner) return Slot(0, index)
        return when {
            index < inner - 1 -> Slot(0, index)
            index == count - 1 -> Slot(0, inner - 1)
            else -> Slot(1, index - (inner - 1))
        }
    }

    /** True when [count] items need the second ring. */
    fun hasOuterRing(count: Int): Boolean = count > ArrowMenuTokens.RING_CAPACITY

    /**
     * When bubble [index] starts to grow, in stagger steps: the inner ring
     * first, round from your thumb, then the outer ring the same way. The
     * caller adds [ArrowMenuTokens.RING_BREATH_MS] before the outer ring.
     */
    fun bloomOrder(index: Int, count: Int): Int {
        val slot = slot(index, count)
        return if (slot.ring == 0) slot.position else ArrowMenuTokens.RING_CAPACITY + slot.position
    }

    /**
     * Centres of [count] bubbles around [center], in item order. [minRadius]
     * is the inner ring's radius when its bubbles fit easily.
     *
     * The outer ring sits one bubble and two gaps further out, its spots
     * spaced for a full ring and filled from your thumb's end. So with only
     * a few apps out there, they gather where your thumb already is instead
     * of spreading to the far end.
     *
     *            outer ◯  ◯  ◯
     *          inner ◯  ◯  ◯  ◯
     *                         (→)
     */
    fun centers(count: Int, center: Offset, side: ArcSide, bubble: Float, gap: Float, minRadius: Float): List<Offset> {
        if (count <= 0) return emptyList()
        val (start, end) = arc(side, ring = 0)
        val innerCount = minOf(count, ArrowMenuTokens.RING_CAPACITY)
        val step = if (innerCount == 1) 0f else (end - start) / (innerCount - 1)
        val radius = radiusFor(abs(step), bubble, gap, minRadius)

        var outerStart = 0f
        var outerStep = 0f
        var outerRadius = 0f
        if (hasOuterRing(count)) {
            val (oStart, oEnd) = arc(side, ring = 1)
            outerStart = oStart
            outerStep = (oEnd - oStart) / (ArrowMenuTokens.OUTER_RING_CAPACITY - 1)
            // Clear of the inner ring, and wide enough that its own bubbles don't touch.
            outerRadius = radiusFor(abs(outerStep), bubble, gap, minRadius = radius + bubble + 2 * gap)
        }
        return List(count) { i ->
            val slot = slot(i, count)
            val (r, degrees) = if (slot.ring == 0) {
                radius to start + step * slot.position
            } else {
                outerRadius to outerStart + outerStep * slot.position
            }
            val radians = degrees * PI / 180.0
            Offset(center.x + (r * cos(radians)).toFloat(), center.y + (r * sin(radians)).toFloat())
        }
    }

    /** The arc for [ring] (0 = inner, 1 = outer) on [side], as start and end angles. */
    private fun arc(side: ArcSide, ring: Int): Pair<Float, Float> {
        val (start, end) = when (side) {
            ArcSide.TopRight -> ArrowMenuTokens.ARC_START to if (ring == 0) ArrowMenuTokens.ARC_END else ArrowMenuTokens.OUTER_ARC_END
            ArcSide.BottomRight, ArcSide.BottomLeft -> ArrowMenuTokens.CORNER_ARC_START to ArrowMenuTokens.CORNER_ARC_END
        }
        // Left thumb: mirror left ↔ right. An angle a becomes 180° − a, so 180° (left) → 0° (right), 270° stays up.
        return if (side == ArcSide.BottomLeft) (180f - start) to (180f - end) else start to end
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
