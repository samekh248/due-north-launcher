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
}
