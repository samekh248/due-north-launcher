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
    fun `crowded arcs grow instead of overlapping`() {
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
}
