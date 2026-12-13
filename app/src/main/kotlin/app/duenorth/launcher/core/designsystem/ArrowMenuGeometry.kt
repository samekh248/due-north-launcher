package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.asin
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
 * The bubbles pack round the arrow like a honeycomb fanned into the arc:
 * rows (rings) of bubbles, each row shifted half a bubble so it nests in
 * the gaps of the row inside it, then pulled in until they almost touch.
 *
 *        ◯ ◯ ◯ ◯ ◯        row 3
 *       ◯ ◯ ◯ ◯           row 2  (offset half a bubble)
 *      ◯ ◯ ◯ ◯            row 1
 *                (→)
 *
 * Along a row, neighbours are at least bubble + gap apart:
 *
 *   chord between neighbours = 2 · r · sin(step / 2)   must be ≥ bubble + gap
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
     * One bubble's spot: its [row] (0 = nearest the arrow), its place [along]
     * that row (0 = your thumb's end), and where it is relative to the arrow's centre.
     */
    data class Spot(val row: Int, val along: Int, val offset: Offset)

    /**
     * Where each of [count] items goes, in item order, relative to the arrow.
     * Any unit works (dp or px) as long as all the sizes share it.
     *
     * Spots fill row by row, from your thumb's end of the arc. Items go into
     * them in order, except the last one (settings), which always sits at
     * the first row's far end, so it never wanders off as you add apps.
     *
     * [maxRise] (two-handed only): how far above the arrow a bubble's centre
     * may go, so the outer rows don't run off the top of the screen.
     */
    fun spots(count: Int, side: ArcSide, bubble: Float, gap: Float, minRadius: Float, maxRise: Float = Float.POSITIVE_INFINITY): List<Spot> {
        if (count <= 0) return emptyList()
        val pitch = bubble + gap
        val rows = mutableListOf<List<Spot>>()
        var placed = 0
        var radius = minRadius
        while (placed < count && rows.size < MAX_ROWS) {
            val k = rows.size
            if (k > 0) {
                val inside = rows.last()
                // Start where a perfect honeycomb row would sit (√3/2 of the pitch further
                // out), then step out until nothing in this row touches the row inside it.
                radius += pitch * HONEYCOMB_ROW
                while (row(k, radius, side, pitch, maxRise).any { c -> inside.any { distance(c.offset, it.offset) < pitch - 0.01f } }) {
                    radius += pitch * 0.01f
                }
            }
            val next = row(k, radius, side, pitch, maxRise)
            rows += next
            placed += next.size
        }
        // The last item (settings) always takes the first row's far end; the others
        // fill the remaining spots in order. So nothing already there moves when you add one.
        val all = rows.flatten()
        val lastAt = rows.first().size - 1
        val rest = all.filterIndexed { i, _ -> i != lastAt }
        return rest.take(count - 1) + all[lastAt]
    }

    /** Centres of [count] bubbles round [center], in item order (see [spots]). Pixels. */
    fun centers(
        count: Int,
        center: Offset,
        side: ArcSide,
        bubble: Float,
        gap: Float,
        minRadius: Float,
        maxRise: Float = Float.POSITIVE_INFINITY,
    ): List<Offset> = spots(count, side, bubble, gap, minRadius, maxRise).map { center + it.offset }

    /**
     * When each item starts to grow, as a rank in the stagger: row by row
     * from the arrow, and along each row from your thumb's end.
     */
    fun bloomOrder(spots: List<Spot>): List<Int> {
        val sorted = spots.indices.sortedWith(compareBy({ spots[it].row }, { spots[it].along }))
        val rank = IntArray(spots.size)
        sorted.forEachIndexed { r, i -> rank[i] = r }
        return rank.toList()
    }

    /**
     * Row [k] at [radius]: as many bubbles as fit along the arc at [pitch]
     * apart, spread evenly so a full row reaches both ends. Odd rows shift
     * half a step so they sit in the gaps of the row inside.
     */
    private fun row(k: Int, radius: Float, side: ArcSide, pitch: Float, maxRise: Float): List<Spot> {
        val start = if (side == ArcSide.TopRight) ArrowMenuTokens.ARC_START else ArrowMenuTokens.CORNER_ARC_START
        var end = if (side == ArcSide.TopRight) ArrowMenuTokens.ARC_END else ArrowMenuTokens.CORNER_ARC_END
        if (side == ArcSide.TopRight && maxRise < radius) {
            // Past 180° the arc climbs above the arrow: stop where it would rise more than maxRise.
            end = minOf(end, 180f + (asin(maxRise / radius) * 180.0 / PI).toFloat())
        }
        val span = end - start
        val minStep = (2 * asin((pitch / 2 / radius).coerceAtMost(1f)) * 180.0 / PI).toFloat()
        val step = span / max(1, (span / minStep).toInt())
        val spots = mutableListOf<Spot>()
        var degrees = start + if (k % 2 == 1) step / 2 else 0f
        while (degrees <= end + 0.01f) {
            // Left thumb: mirror left ↔ right. An angle a becomes 180° − a, so 180° (left) → 0° (right), 270° stays up.
            val a = if (side == ArcSide.BottomLeft) 180f - degrees else degrees
            val radians = a * PI / 180.0
            spots += Spot(k, spots.size, Offset((radius * cos(radians)).toFloat(), (radius * sin(radians)).toFloat()))
            degrees += step
        }
        return spots
    }

    /** A perfect honeycomb's rows are √3/2 of the pitch apart. */
    private const val HONEYCOMB_ROW = 0.866f

    /** More rows than quick access can ever fill; a guard against an endless loop. */
    private const val MAX_ROWS = 6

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
