package app.duenorth.launcher.feature.settings

import app.duenorth.launcher.data.settings.Hand
import app.duenorth.launcher.data.settings.LauncherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsItemsTest {

    /** Records the last update so we can check what a tap would do. */
    private class FakeActions : SettingsActions {
        var settings = LauncherSettings()
        override fun update(transform: (LauncherSettings) -> LauncherSettings) { settings = transform(settings) }
        override fun requestNotificationAccess() = Unit
        override fun requestCalendarAccess() = Unit
        override fun backup() = Unit
        override fun restore() = Unit
        override fun chooseBackground() = Unit
        override fun clearBackground() = Unit
    }

    private val actions = FakeActions()
    private fun items(category: SettingsCategory) = settingItems(category, actions.settings, AccessState(), null, actions)
    private fun all() = SettingsCategory.entries.map { it to items(it) }

    @Test
    fun `tapping a toggle flips its setting`() {
        val reduceMotion = items(SettingsCategory.Accessibility).filterIsInstance<SettingItem.Toggle>().first { it.key == "reduce_motion" }
        reduceMotion.onFlip()
        assertTrue(actions.settings.reduceMotion)
    }

    @Test
    fun `picking an accent applies it`() {
        val accent = items(SettingsCategory.Look).filterIsInstance<SettingItem.Choice>().first { it.key == "accent" }
        accent.options.first { it.label == "teal" }.onPick()
        assertEquals("teal", actions.settings.accent.label)
    }

    @Test
    fun `one-handed is a choice in accessibility and shows in the summary`() {
        val hand = items(SettingsCategory.Accessibility).filterIsInstance<SettingItem.Choice>().first { it.key == "hand" }
        assertEquals(listOf("off", "right", "left"), hand.options.map { it.label })
        hand.options.first { it.label == "right" }.onPick()
        assertEquals(Hand.Right, actions.settings.hand)
        assertTrue(SettingsCategory.Accessibility.summary(actions.settings, AccessState()).endsWith("right hand"))
        assertTrue(searchSettings("thumb", all()).any { it.item.key == "hand" })
    }

    @Test
    fun `search matches titles, descriptions and options`() {
        assertEquals(listOf("reduce_motion"), searchSettings("motion", all()).map { it.item.key }.filter { it == "reduce_motion" })
        assertTrue(searchSettings("teal", all()).any { it.item.key == "accent" })
        assertTrue(searchSettings("proton", all()).any { it.item.key == "notification_access" })
        assertTrue(searchSettings("", all()).isEmpty())
        assertTrue(searchSettings("zzz", all()).isEmpty())
    }

    @Test
    fun `summaries describe current values`() {
        val s = LauncherSettings()
        assertEquals("dark · orange", SettingsCategory.Look.summary(s, AccessState()))
        assertEquals("7 pins · status lines on", SettingsCategory.Home.summary(s, AccessState()))
        assertEquals("offline · notifications + calendar", SettingsCategory.Privacy.summary(s, AccessState(true, true)))
        assertEquals("dark · orange · your photo", SettingsCategory.Look.summary(s.copy(backgroundImage = 1L), AccessState()))
    }

    @Test
    fun `remove photo only shows when there is one`() {
        assertTrue(items(SettingsCategory.Look).none { it.key == "background_clear" })
        actions.settings = actions.settings.copy(backgroundImage = 42L)
        assertTrue(items(SettingsCategory.Look).any { it.key == "background_clear" })
    }

    @Test
    fun `home lists messaging apps, starting with the default texting app`() {
        val home = items(SettingsCategory.Home)
        assertTrue(home.any { it is SettingItem.Label && it.title == "messaging apps" })
        assertTrue(home.any { it.key == "messaging_default" })
        assertTrue(home.any { it.key == "messaging_show_all" })
        // Labels are headings, not settings: search never returns them.
        assertTrue(searchSettings("messaging", all()).none { it.item is SettingItem.Label })
    }
}
