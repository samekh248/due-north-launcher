package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrowMenuGeometryTest {

    private val center = Offset(1000f, 500f)

    @Test
    fun `two-handed arc starts straight below the arrow`() {
        val centers = ArrowMenuGeometry.centers(5, center, ArcSide.TopRight, bubble = 56f, gap = 8f, minRadius = 112f)
        assertEquals(5, centers.size)
        assertEquals(center.x, centers[0].x, 0.01f)
        assertEquals(center.y + 112f, centers[0].y, 0.01f)
        // Every bubble is left of (or level with) the arrow, never off the right edge.
        centers.forEach { assertTrue(it.x <= center.x + 0.01f) }
    }

    @Test
    fun `left thumb mirrors the right thumb`() {
        val right = ArrowMenuGeometry.centers(4, center, ArcSide.BottomRight, 56f, 8f, 150f)
        val left = ArrowMenuGeometry.centers(4, center, ArcSide.BottomLeft, 56f, 8f, 150f)
        right.zip(left).forEach { (r, l) ->
            assertEquals(center.x - r.x, l.x - center.x, 0.01f)
            assertEquals(r.y, l.y, 0.01f)
        }
    }

    @Test
    fun `neighbours never touch`() {
        val centers = ArrowMenuGeometry.centers(6, center, ArcSide.BottomRight, 56f, 8f, 150f)
        centers.zipWithNext().forEach { (a, b) ->
            assertTrue(ArrowMenuGeometry.distance(a, b) >= 64f - 0.01f)
        }
    }

    @Test
    fun `picking finds the nearest bubble in reach, and nothing over the arrow`() {
        val centers = listOf(Offset(0f, 100f), Offset(100f, 100f))
        assertEquals(1, ArrowMenuGeometry.pick(Offset(90f, 110f), Offset.Zero, centers, reach = 48f, cancelZone = 36f))
        assertNull(ArrowMenuGeometry.pick(Offset(50f, 300f), Offset.Zero, centers, reach = 48f, cancelZone = 36f))
        assertNull(ArrowMenuGeometry.pick(Offset(5f, 5f), Offset.Zero, listOf(Offset(10f, 10f)), reach = 48f, cancelZone = 36f))
    }

    // Two bubbles 64px apart; the midpoint is x = 32.
    private val pair = listOf(Offset(0f, 200f), Offset(64f, 200f))

    @Test
    fun `a thumb just past the midpoint keeps the bubble it was on`() {
        val justPast = Offset(36f, 200f) // nearer B, but only by 8px
        assertEquals(1, ArrowMenuGeometry.pick(justPast, Offset.Zero, pair, reach = 48f, cancelZone = 36f))
        assertEquals(0, ArrowMenuGeometry.pick(justPast, Offset.Zero, pair, reach = 48f, cancelZone = 36f, current = 0, stick = 14f))
    }

    @Test
    fun `the pick moves once the other bubble is clearly nearer`() {
        val onB = Offset(50f, 200f)
        assertEquals(1, ArrowMenuGeometry.pick(onB, Offset.Zero, pair, reach = 48f, cancelZone = 36f, current = 0, stick = 14f))
    }

    @Test
    fun `the pick lets go when the thumb leaves it, and over the arrow`() {
        val farAway = Offset(0f, 300f) // 100px from A: past reach + stick
        assertNull(ArrowMenuGeometry.pick(farAway, Offset.Zero, pair, reach = 48f, cancelZone = 36f, current = 0, stick = 14f))
        assertNull(ArrowMenuGeometry.pick(Offset(5f, 5f), Offset.Zero, pair, reach = 48f, cancelZone = 36f, current = 0, stick = 14f))
    }

    @Test
    fun `crossing the gap just past a bubble's reach keeps it picked`() {
        val inGap = Offset(-55f, 200f) // 55px from A: past reach 48, within 48 + 14
        assertNull(ArrowMenuGeometry.pick(inGap, Offset.Zero, pair, reach = 48f, cancelZone = 36f))
        assertEquals(0, ArrowMenuGeometry.pick(inGap, Offset.Zero, pair, reach = 48f, cancelZone = 36f, current = 0, stick = 14f))
    }

    // ----- two rows -----

    private val sides = listOf(ArcSide.TopRight, ArcSide.BottomRight, ArcSide.BottomLeft)

    @Test
    fun `quick access is two rows, four then five`() {
        val spots = ArrowMenuGeometry.spots(ArrowMenuTokens.MAX_SHORTCUTS, ArcSide.BottomRight, 56f, 4f, 118f)
        assertEquals(4, spots.count { it.row == 0 })
        assertEquals(5, spots.count { it.row == 1 })
    }

    @Test
    fun `nothing overlaps, for any count on any side`() {
        sides.forEach { side ->
            (1..ArrowMenuTokens.MAX_SHORTCUTS).forEach { count ->
                val firstRow = if (side == ArcSide.TopRight) 100f else 118f // the real tokens, in dp
                val centers = ArrowMenuGeometry.centers(count, center, side, 56f, 4f, firstRow, maxRise = 100f)
                assertEquals(count, centers.size)
                for (a in centers.indices) for (b in a + 1 until centers.size) {
                    assertTrue("$side $count: $a/$b", ArrowMenuGeometry.distance(centers[a], centers[b]) >= 60f - 0.02f)
                }
            }
        }
    }

    @Test
    fun `each row runs the whole arc, end to end`() {
        val spots = ArrowMenuGeometry.spots(ArrowMenuTokens.MAX_SHORTCUTS, ArcSide.BottomRight, 56f, 4f, 118f)
        listOf(0, 1).forEach { row ->
            val inRow = spots.filter { it.row == row }.sortedBy { it.along }
            // Right thumb: from level-left of the arrow (y = 0) to straight above it (x = 0).
            assertEquals(0f, inRow.first().offset.y, 0.01f)
            assertEquals(0f, inRow.last().offset.x, 0.01f)
        }
    }

    @Test
    fun `the second row falls in the first row's gaps`() {
        val spots = ArrowMenuGeometry.spots(ArrowMenuTokens.MAX_SHORTCUTS, ArcSide.BottomRight, 56f, 4f, 118f)
        val angle = { s: ArrowMenuGeometry.Spot -> kotlin.math.atan2(s.offset.y, s.offset.x) }
        val first = spots.filter { it.row == 0 }.map(angle)
        // The ends line up by design; the three in between sit in the gaps. (By place along
        // the row, not by angle: atan2 jumps from +180° to −180° right at the arc's start.)
        val second = spots.filter { it.row == 1 }
        val middle = second.filter { it.along in 1 until second.size - 1 }.map(angle)
        assertEquals(3, middle.size)
        middle.forEach { a -> assertTrue(first.none { kotlin.math.abs(it - a) < 0.01f }) }
    }

    @Test
    fun `two-handed, nothing rises more than the limit above the arrow`() {
        val spots = ArrowMenuGeometry.spots(ArrowMenuTokens.MAX_SHORTCUTS, ArcSide.TopRight, 56f, 4f, 100f, maxRise = 100f)
        spots.forEach { assertTrue(it.offset.y >= -100.01f) }
        // And nothing crosses to the right of the arrow (it sits by the screen's right edge).
        spots.forEach { assertTrue(it.offset.x <= 0.01f) }
    }

    @Test
    fun `settings always keeps the first row's far end`() {
        (1..ArrowMenuTokens.MAX_SHORTCUTS).forEach { count ->
            val spots = ArrowMenuGeometry.spots(count, ArcSide.BottomRight, 56f, 4f, 118f)
            val firstRow = spots.filter { it.row == 0 }
            assertEquals(0, spots.last().row)
            assertEquals(firstRow.maxOf { it.along }, spots.last().along)
            // Everything else fills row by row, from the thumb's end.
            val apps = spots.dropLast(1)
            assertEquals(apps.sortedWith(compareBy({ it.row }, { it.along })), apps)
        }
    }

    @Test
    fun `the first row blooms before the second`() {
        val spots = ArrowMenuGeometry.spots(ArrowMenuTokens.MAX_SHORTCUTS, ArcSide.BottomRight, 56f, 4f, 118f)
        val order = ArrowMenuGeometry.bloomOrder(spots)
        assertEquals(spots.indices.toSet(), order.toSet())
        for (a in spots.indices) for (b in spots.indices) {
            if (spots[a].row < spots[b].row) assertTrue(order[a] < order[b])
        }
    }
}
