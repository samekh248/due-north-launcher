package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.graphics.ColorMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LuminosityTest {

    /** Applies a ColorMatrix to one RGBA pixel (0–255), like the GPU does. */
    private fun ColorMatrix.apply(r: Float, g: Float, b: Float, a: Float = 255f): FloatArray =
        FloatArray(4) { row -> this[row, 0] * r + this[row, 1] * g + this[row, 2] * b + this[row, 3] * a + this[row, 4] }

    private fun luminance(p: FloatArray) = 0.2126f * p[0] + 0.7152f * p[1] + 0.0722f * p[2]

    @Test
    fun `strength 0 changes nothing`() {
        val out = luminosityMatrix(0f, 0.13f).apply(240f, 100f, 10f)
        assertEquals(240f, out[0], 0.001f)
        assertEquals(100f, out[1], 0.001f)
        assertEquals(10f, out[2], 0.001f)
    }

    @Test
    fun `strength 1 moves every pixel to the target brightness`() {
        val out = luminosityMatrix(1f, 0.5f).apply(240f, 100f, 10f)
        assertEquals(127.5f, luminance(out), 0.01f)
    }

    @Test
    fun `brightness moves towards the target but hue is kept`() {
        val before = floatArrayOf(240f, 100f, 10f) // the orange glow
        val out = luminosityMatrix(0.45f, 0.13f).apply(before[0], before[1], before[2])
        assertTrue(luminance(out) < luminance(before))
        // The same amount is added to every channel, so the gaps between them (the hue) stay put.
        assertEquals(before[0] - before[1], out[0] - out[1], 0.001f)
        assertEquals(before[1] - before[2], out[1] - out[2], 0.001f)
        assertEquals(255f, out[3], 0.001f) // alpha untouched
    }

    @Test
    fun `then applies the first matrix and then the second`() {
        val double = ColorMatrix().apply { setToScale(2f, 2f, 2f, 1f) }
        val plus10 = ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, 10f, 0f, 1f, 0f, 0f, 10f, 0f, 0f, 1f, 0f, 10f, 0f, 0f, 0f, 1f, 0f))
        val out = double.then(plus10).apply(5f, 5f, 5f)
        assertEquals(20f, out[0], 0.001f) // (5 × 2) + 10, not (5 + 10) × 2
    }
}
