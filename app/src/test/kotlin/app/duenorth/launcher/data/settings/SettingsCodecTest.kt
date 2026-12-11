package app.duenorth.launcher.data.settings

import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.IconColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsCodecTest {

    @Test
    fun `settings survive a round trip`() {
        val original = LauncherSettings(
            themeMode = ThemeMode.Light,
            accent = AccentColor.Teal,
            iconColor = IconColor.Purple,
            glowDrift = false,
            glass = GlassStrength.Dense,
            albumArtBackground = false,
            showGhostWord = false,
            marqueeText = "good morning · don't forget = keys: café ☕",
            textSize = TextSize.Large,
            highContrast = true,
            hand = Hand.Right,
            messagingApps = listOf("org.thoughtcrime.securesms/.RoutingActivity", "com.whatsapp/.Main", "a/.B", "c/.D"),
            hiddenHomeRows = setOf("Camera", "Maps"),
            pinnedApps = listOf("com.spotify.music/.MainActivity", "notion.id/.MainActivity"),
            arrowShortcuts = listOf("com.google.android.apps.maps/.MapsActivity", "a/.B"),
            arrowShortcutsOn = false,
            musicShortcuts = listOf("album:tom+petty%00wildflowers", "playlist:auto%3Arecent"),
            musicOnly = true,
        )
        assertEquals(original, SettingsCodec.decode(SettingsCodec.encode(original)))
    }

    @Test
    fun `unknown values fall back to defaults`() {
        val decoded = SettingsCodec.decode("format=1\naccent=Chartreuse\nreduce_motion=maybe\n")
        assertEquals(LauncherSettings(), decoded)
    }

    @Test
    fun `new installs follow the system theme`() {
        assertEquals(ThemeMode.System, LauncherSettings().themeMode)
    }

    @Test
    fun `system mode follows android, the others ignore it`() {
        assertEquals(true, ThemeMode.System.isDark(systemIsDark = true))
        assertEquals(false, ThemeMode.System.isDark(systemIsDark = false))
        assertEquals(true, ThemeMode.Dark.isDark(systemIsDark = false))
        assertEquals(false, ThemeMode.Light.isDark(systemIsDark = true))
    }

    @Test
    fun `a file that isn't a backup is rejected`() {
        assertNull(SettingsCodec.decode("hello world"))
    }
}
