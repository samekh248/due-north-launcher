package app.duenorth.launcher.data.settings

import app.duenorth.launcher.core.designsystem.AccentColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {

    @Test
    fun `an update keeps your home as everyday`() {
        val migrated = Modes.fromLegacy(
            hiddenHomeRows = setOf("Maps"),
            pinnedApps = listOf("a/.A"),
            quickAccess = listOf("b/.B"),
            quickAccessOn = false,
            musicShortcuts = listOf("album:x"),
            musicOnly = false,
        )
        val everyday = Modes.find(migrated.modes, Modes.EVERYDAY)
        assertEquals(setOf("Maps"), everyday.hiddenHomeRows)
        assertEquals(listOf("a/.A"), everyday.pinnedApps)
        assertEquals(listOf("b/.B"), everyday.quickAccess)
        assertFalse(everyday.quickAccessOn)
        assertEquals(listOf("album:x"), Modes.find(migrated.modes, Modes.MUSIC).musicShortcuts)
        assertEquals(Modes.EVERYDAY, migrated.activeId)
        assertEquals(Modes.EVERYDAY, migrated.defaultId)
    }

    @Test
    fun `music only becomes the music mode, and your default`() {
        val migrated = Modes.fromLegacy(emptySet(), emptyList(), emptyList(), true, emptyList(), musicOnly = true)
        assertEquals(Modes.MUSIC, migrated.activeId)
        assertEquals(Modes.MUSIC, migrated.defaultId)
        val settings = LauncherSettings(modes = migrated.modes, activeModeId = migrated.activeId)
        assertTrue(settings.musicOnly)
    }

    @Test
    fun `new modes copy the one you're in, up to six`() {
        var modes = Modes.builtIns
        val workout = Modes.find(modes, Modes.WORKOUT)
        val (added, id) = Modes.add(modes, workout)
        assertEquals("my-1", id)
        assertEquals("new mode", added.last().name)
        assertEquals(workout.hiddenHomeRows, added.last().hiddenHomeRows)
        modes = added
        repeat(5) { modes = Modes.add(modes, workout).first }
        assertEquals(Modes.MAX, modes.size)
        assertNull(Modes.add(modes, workout).second)
        assertEquals(listOf("new mode", "new mode 2", "new mode 3"), modes.drop(3).map { it.name })
    }

    @Test
    fun `built-in modes can't be deleted, yours can`() {
        val (modes, id) = Modes.add(Modes.builtIns, Modes.builtIns.first())
        assertEquals(Modes.builtIns, Modes.delete(Modes.builtIns, Modes.MUSIC))
        assertEquals(Modes.builtIns, Modes.delete(modes, id!!))
    }

    @Test
    fun `move earlier swaps with the mode above`() {
        assertEquals(listOf("everyday", "music", "workout"), Modes.moveEarlier(Modes.builtIns, Modes.MUSIC).map { it.id })
        assertEquals(Modes.builtIns, Modes.moveEarlier(Modes.builtIns, Modes.EVERYDAY))
    }

    @Test
    fun `a mode's accent and text win over look's`() {
        val s = LauncherSettings(accent = AccentColor.Orange, marqueeText = "hi", activeModeId = Modes.WORKOUT)
        assertEquals(AccentColor.Lime, s.activeAccent)
        assertEquals("hi", s.activeMarqueeText)
        val own = s.editMode { it.copy(marqueeText = "push · pull") }
        assertEquals("push · pull", own.activeMarqueeText)
        // Everyday has neither, so look's show.
        assertEquals(AccentColor.Orange, own.copy(activeModeId = Modes.EVERYDAY).activeAccent)
    }

    @Test
    fun `saved modes survive a round trip, and bad text gives null`() {
        val modes = Modes.builtIns + LauncherMode("my-1", "road trip", accent = AccentColor.Cyan, pinnedApps = listOf("a/.A"))
        assertEquals(modes, ModesJson.decode(ModesJson.encode(modes)))
        assertNull(ModesJson.decode("not json"))
        assertNull(ModesJson.decode(null))
    }

    @Test
    fun `a removed accent falls back to look's, and missing built-ins come back`() {
        val text = """[{"id":"my-1","name":"x","accent":"Chartreuse"}]"""
        val decoded = ModesJson.decode(text)!!
        assertNull(decoded.first { it.id == "my-1" }.accent)
        assertTrue(Modes.BUILT_IN_IDS.all { id -> decoded.any { it.id == id } })
    }

    @Test
    fun `a gone mode falls back to the first`() {
        val s = LauncherSettings(activeModeId = "deleted")
        assertEquals(Modes.EVERYDAY, s.mode.id)
    }

    @Test
    fun `names are tidied, lowercase and short`() {
        assertEquals("road trip", Modes.cleanName("  Road   Trip ", "old"))
        assertEquals("old", Modes.cleanName("   ", "old"))
        assertEquals(Modes.MAX_NAME_LENGTH, Modes.cleanName("x".repeat(40), "old").length)
    }
}
