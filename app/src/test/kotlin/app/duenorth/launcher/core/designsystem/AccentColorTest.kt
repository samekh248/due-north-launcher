package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.graphics.Color
import app.duenorth.launcher.core.designsystem.components.toHsv
import app.duenorth.launcher.data.settings.CustomColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentColorTest {

    @Test
    fun `presets keep the names older versions saved`() {
        assertEquals(listOf("Orange", "Magenta", "Cyan", "Lime", "Red", "Teal", "Purple", "Amber"), AccentColor.presets.map { it.key })
        AccentColor.presets.forEach { assertEquals(it, AccentColor.fromKey(it.key)) }
        // A preset's text shade on dark is the colour itself, as before.
        assertEquals(AccentColor.Orange.color, AccentColor.Orange.forText(dark = true))
    }

    @Test
    fun `hex keys read back as custom colours`() {
        val blue = AccentColor.fromKey("#3a7bff")!!
        assertTrue(blue.isCustom)
        assertEquals(Color(0xFF3A7BFF), blue.color)
        assertEquals("#3a7bff", AccentColor.toHex(blue.color))
        assertNull(AccentColor.fromKey("#3a7bf"))
        assertNull(AccentColor.fromKey("Chartreuse"))
        assertNull(AccentColor.parseHex("#gg0000"))
    }

    @Test
    fun `a custom colour's text shades are always readable`() {
        listOf(0xFF3A7BFF, 0xFFFFFF66, 0xFF0A1A40, 0xFF808080, 0xFF000000, 0xFFFFFFFF).forEach { argb ->
            val accent = AccentColor.custom(Color(argb))
            assertTrue("$argb on light", contrast(accent.onLight, LightBackground) >= 4.5f)
            assertTrue("$argb on dark", contrast(accent.onDark, DarkBackground) >= 4.5f)
        }
        // One that already reads well on dark is left exactly as picked.
        val bright = AccentColor.custom(Color(0xFFFFD166))
        assertEquals(bright.color, bright.onDark)
    }

    @Test
    fun `hsv round trips`() {
        val hsv = Color(0xFF3A7BFF).toHsv()
        assertEquals("#3a7bff", AccentColor.toHex(Color.hsv(hsv[0], hsv[1], hsv[2])))
        assertEquals(0f, Color(0xFF808080).toHsv()[1], 0.001f) // grey has no saturation
    }

    @Test
    fun `your colours keep the newest four, without repeats or presets`() {
        var list = emptyList<String>()
        listOf("#111111", "#222222", "#333333", "#444444", "#555555", "#222222").forEach {
            list = CustomColors.remember(list, AccentColor.fromKey(it)!!)
        }
        assertEquals(listOf("#222222", "#555555", "#444444", "#333333"), list)
        assertEquals(list, CustomColors.remember(list, AccentColor.Orange))
        assertEquals(list, CustomColors.decode(CustomColors.encode(list)))
        assertEquals(listOf("#3a7bff"), CustomColors.decode("#3a7bff, nonsense,,#3A7BFF"))
    }
}
