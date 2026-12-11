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
        assertEquals(AccentColor.Lime.color, IconColor(AccentColor.Lime).resolve(dark = true, neutral = text))
        assertEquals(AccentColor.Lime.onLight, IconColor(AccentColor.Lime).resolve(dark = false, neutral = text))
    }

    @Test
    fun `the icon colour is independent of the accent`() {
        val colors = dueNorthColors(dark = true, accent = AccentColor.Orange, highContrast = false, iconColor = IconColor(AccentColor.Cyan))
        assertEquals(AccentColor.Cyan.color, colors.homeIcon)
        assertEquals(AccentColor.Orange.color, colors.accent)
    }

    @Test
    fun `icon colours are saved by key, custom ones too`() {
        IconColor.presets.forEach { assertEquals(it, IconColor.fromKey(it.key)) }
        val mine = IconColor(AccentColor.custom(Color(0xFF3A7BFF)))
        assertEquals("#3a7bff", mine.key)
        assertEquals(mine, IconColor.fromKey("#3a7bff"))
        assertEquals(null, IconColor.fromKey("Chartreuse"))
    }

    @Test
    fun `every coloured choice matches an accent swatch by name`() {
        IconColor.presets.forEach { icon -> icon.shade?.let { assertEquals(it.label, icon.label) } }
    }
}
