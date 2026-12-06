package app.duenorth.launcher.data.settings

import app.duenorth.launcher.core.designsystem.AccentColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsCodecTest {

    @Test
    fun `settings survive a round trip`() {
        val original = LauncherSettings(
            themeMode = ThemeMode.Light,
            accent = AccentColor.Teal,
            glowDrift = false,
            glass = GlassStrength.Dense,
            albumArtBackground = false,
            showGhostWord = false,
            textSize = TextSize.Large,
            highContrast = true,
            hand = Hand.Right,
            messagingApps = listOf("org.thoughtcrime.securesms/.RoutingActivity", "com.whatsapp/.Main", "a/.B", "c/.D"),
            hiddenHomeRows = setOf("Camera", "Maps"),
            pinnedApps = listOf("com.spotify.music/.MainActivity", "notion.id/.MainActivity"),
        )
        assertEquals(original, SettingsCodec.decode(SettingsCodec.encode(original)))
    }

    @Test
    fun `unknown values fall back to defaults`() {
        val decoded = SettingsCodec.decode("format=1\naccent=Chartreuse\nreduce_motion=maybe\n")
        assertEquals(LauncherSettings(), decoded)
    }

    @Test
    fun `a file that isn't a backup is rejected`() {
        assertNull(SettingsCodec.decode("hello world"))
    }
}
