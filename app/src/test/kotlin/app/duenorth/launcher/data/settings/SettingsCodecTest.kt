package app.duenorth.launcher.data.settings

import androidx.compose.ui.graphics.Color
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
            iconColor = IconColor(AccentColor.Purple),
            glowDrift = false,
            glass = GlassStrength.Dense,
            albumArtBackground = false,
            showGhostWord = false,
            matrixText = false,
            marqueeText = "good morning · don't forget = keys: café ☕",
            textSize = TextSize.Large,
            highContrast = true,
            hand = Hand.Right,
            messagingApps = listOf("org.thoughtcrime.securesms/.RoutingActivity", "com.whatsapp/.Main", "a/.B", "c/.D"),
            hiddenApps = listOf("com.bank.app/.Main", "e/.F"),
            modes = Modes.builtIns.map { mode ->
                if (mode.id == Modes.EVERYDAY) {
                    mode.copy(
                        hiddenHomeRows = setOf("Camera", "Maps"),
                        pinnedApps = listOf("com.spotify.music/.MainActivity", "notion.id/.MainActivity"),
                        quickAccess = listOf("com.google.android.apps.maps/.MapsActivity", "a/.B"),
                        quickAccessOn = false,
                        marqueeText = "rise = shine",
                    )
                } else {
                    mode.copy(musicShortcuts = listOf("album:tom+petty%00wildflowers", "playlist:auto%3Arecent"))
                }
            } + LauncherMode("my-1", "road trip", opensTo = ModeRoot.Music, accent = AccentColor.Cyan),
            activeModeId = Modes.WORKOUT,
            defaultModeId = "my-1",
        )
        assertEquals(original, SettingsCodec.decode(SettingsCodec.encode(original)))
    }

    @Test
    fun `custom colours survive a round trip, in look, icons, modes and your colours`() {
        val blue = AccentColor.custom(Color(0xFF3A7BFF))
        val pink = AccentColor.custom(Color(0xFFFF6F91))
        val original = LauncherSettings(
            accent = blue,
            iconColor = IconColor(pink),
            customColors = listOf("#3a7bff", "#ff6f91"),
            modes = Modes.builtIns + LauncherMode("my-1", "road trip", accent = pink),
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(original))
        assertEquals(original, decoded)
        assertEquals(pink, decoded!!.modes.last().accent)
    }

    @Test
    fun `a mode accent we can't read falls back to same as look`() {
        val json = """[{"id":"my-1","name":"x","accent":"Chartreuse"}]"""
        assertNull(ModesJson.decode(json)!!.first { it.id == "my-1" }.accent)
        // Older saves wrote the preset's name: still read.
        val old = """[{"id":"my-1","name":"x","accent":"Lime"}]"""
        assertEquals(AccentColor.Lime, ModesJson.decode(old)!!.first { it.id == "my-1" }.accent)
    }

    @Test
    fun `a backup from before modes restores its home as everyday`() {
        val old = "format=1\nhidden_home_rows=Camera\npinned_apps=a/.A\nmusic_only=true\nmusic_shortcuts=album:x\n"
        val decoded = SettingsCodec.decode(old)!!
        assertEquals(setOf("Camera"), Modes.find(decoded.modes, Modes.EVERYDAY).hiddenHomeRows)
        assertEquals(listOf("a/.A"), Modes.find(decoded.modes, Modes.EVERYDAY).pinnedApps)
        // Music only was on: you land in music, and it's your default.
        assertEquals(Modes.MUSIC, decoded.activeModeId)
        assertEquals(Modes.MUSIC, decoded.defaultModeId)
        assertEquals(listOf("album:x"), decoded.musicShortcuts)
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
