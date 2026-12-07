package app.duenorth.launcher.data.apps

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** Plain JVM tests: run in a second with `./gradlew testDebugUnitTest`, no device needed. */
class AppGroupingTest {

    @Test
    fun `initial strips accents and uppercases`() {
        assertEquals("E", AppGrouping.initialOf("éclair"))
        assertEquals("U", AppGrouping.initialOf("Über"))
        assertEquals("M", AppGrouping.initialOf("  maps"))
    }

    @Test
    fun `non letters go under hash`() {
        assertEquals(AppGrouping.OTHER, AppGrouping.initialOf("7-Zip"))
        assertEquals(AppGrouping.OTHER, AppGrouping.initialOf(""))
        assertEquals(AppGrouping.OTHER, AppGrouping.initialOf("微信"))
    }

    @Test
    fun `groups are sorted case-insensitively with hash last`() {
        val labels = listOf("zoom", "1Password", "Camera", "calendar", "Éditions", "maps")
        val groups = AppGrouping.group(labels, label = { it }, locale = Locale.US)

        assertEquals(listOf("C", "E", "M", "Z", "#"), groups.map { it.first })
        assertEquals(listOf("calendar", "Camera"), groups.first().second)
    }
}
