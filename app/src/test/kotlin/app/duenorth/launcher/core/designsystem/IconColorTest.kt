package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class IconColorTest {

    private val text = Color(0xFF123456)

    @Test
    fun `neutral icons use the text colour`() {
        assertEquals(text, IconColor.Neutral.resolve(dark = true, neutral = text))
        val colors = dueNorthColors(dark = false, accent = AccentColor.Orange, highContrast = false)
        assertEquals(colors.text, colors.homeIcon)
    }

    @Test
    fun `coloured icons use the bright shade on dark and the readable shade on light`() {
        assertEquals(AccentColor.Lime.color, IconColor.Lime.resolve(dark = true, neutral = text))
        assertEquals(AccentColor.Lime.onLight, IconColor.Lime.resolve(dark = false, neutral = text))
    }

    @Test
    fun `the icon colour is independent of the accent`() {
        val colors = dueNorthColors(dark = true, accent = AccentColor.Orange, highContrast = false, iconColor = IconColor.Cyan)
        assertEquals(AccentColor.Cyan.color, colors.homeIcon)
        assertEquals(AccentColor.Orange.color, colors.accent)
    }

    @Test
    fun `every coloured choice matches an accent swatch by name`() {
        IconColor.entries.forEach { icon -> icon.shade?.let { assertEquals(it.label, icon.label) } }
    }
}
