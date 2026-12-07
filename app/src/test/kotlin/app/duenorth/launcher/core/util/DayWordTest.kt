package app.duenorth.launcher.core.util

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DayWordTest {
    @Test
    fun `day word is the lowercase full day name`() {
        assertEquals("saturday", dayWord(LocalDate.of(2026, 12, 5), Locale.US))
        assertEquals("lundi", dayWord(LocalDate.of(2026, 12, 7), Locale.FRANCE))
    }
}
