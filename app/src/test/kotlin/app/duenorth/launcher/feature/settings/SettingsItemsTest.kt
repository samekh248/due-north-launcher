package app.duenorth.launcher.feature.settings

import app.duenorth.launcher.core.designsystem.IconColor
import app.duenorth.launcher.data.settings.Hand
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.home.HomeRow
import app.duenorth.launcher.feature.home.toggleHomeRow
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
        var askedForHome = 0
        override fun requestDefaultHome() { askedForHome++ }
        override fun chooseHomeApp() = Unit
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
    fun `picking an icon colour applies it, with a preview right under it`() {
        val look = items(SettingsCategory.Look)
        val choice = look.filterIsInstance<SettingItem.Choice>().first { it.key == "icon_color" }
        // Neutral first and selected on a new install (the spec's look), then the accent shades.
        assertEquals("neutral", choice.options.first().label)
        assertTrue(choice.options.first().selected && choice.options.first().neutralSwatch)
        assertEquals(IconColor.entries.size, choice.options.size)
        // The live preview sits straight after the swatches.
        assertEquals("icon_preview", look[look.indexOf(choice) + 1].key)

        choice.options.first { it.label == "cyan" }.onPick()
        assertEquals(IconColor.Cyan, actions.settings.iconColor)
        assertTrue("cyan icons" in SettingsCategory.Look.summary(actions.settings, AccessState()))
        assertTrue(searchSettings("icons", all()).any { it.item.key == "icon_color" })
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
        assertEquals("system · orange", SettingsCategory.Look.summary(s, AccessState()))
        val isHome = AccessState(defaultHome = true)
        assertEquals("all rows on · status lines on", SettingsCategory.Home.summary(s, isHome))
        assertEquals(
            "5 of 7 rows on · 2 pinned · status lines on",
            SettingsCategory.Home.summary(s.copy(hiddenHomeRows = setOf("Camera", "Maps"), pinnedApps = listOf("a/.A", "b/.B")), isHome),
        )
        // Until Due North is the home app, the permissions summary says so first.
        assertEquals("not your home app yet · notifications + calendar", SettingsCategory.Permissions.summary(s, AccessState(true, true)))
        assertEquals("notifications + calendar", SettingsCategory.Permissions.summary(s, AccessState(true, true, defaultHome = true)))
        // Music offline mode leads the music summary when it's on.
        assertTrue(SettingsCategory.Music.summary(s.copy(plexOffline = true), AccessState()).startsWith("offline mode on"))
        assertEquals("system · orange · your photo", SettingsCategory.Look.summary(s.copy(backgroundImage = 1L), AccessState()))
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
        // The list of apps to add stays folded until you ask for it.
        assertTrue(home.any { it.key == "messaging_adding" })
        assertTrue(home.none { it.key == "messaging_show_all" })
        // Labels are headings, not settings: search never returns them.
        assertTrue(searchSettings("messaging", all()).none { it.item is SettingItem.Label })
    }

    @Test
    fun `every built-in row can be switched off except phone, messages and settings`() {
        val home = items(SettingsCategory.Home)
        val locked = home.filterIsInstance<SettingItem.Locked>().map { it.key }
        assertEquals(listOf("row/Phone", "row/Messages", "row/settings"), locked)
        val camera = home.filterIsInstance<SettingItem.Toggle>().first { it.key == "row/Camera" }
        assertTrue(camera.on)
        camera.onFlip()
        assertEquals(setOf("Camera"), actions.settings.hiddenHomeRows)
        assertEquals(HomeRow.entries - HomeRow.Camera, HomeRow.visible(actions.settings))
        // Search finds rows by what you'd want to do with them.
        assertTrue(searchSettings("hide camera", all()).any { it.item.key == "row/Camera" })
    }

    @Test
    fun `music only is the first switch in home screen, and leads both summaries`() {
        val first = items(SettingsCategory.Home).first()
        assertEquals("music_only", first.key)
        (first as SettingItem.Toggle).onFlip()
        assertTrue(actions.settings.musicOnly)
        assertEquals("music only · home hidden", SettingsCategory.Home.summary(actions.settings, AccessState(defaultHome = true)))
        assertTrue("music only" in SettingsCategory.Music.summary(actions.settings, AccessState()))
        assertTrue(searchSettings("hide home", all()).any { it.item.key == "music_only" })
    }

    @Test
    fun `phone and messages stay on even if a backup says they're hidden`() {
        val s = LauncherSettings(hiddenHomeRows = setOf("Phone", "Messages", "Music"))
        assertEquals(HomeRow.entries - HomeRow.Music, HomeRow.visible(s))
        assertEquals(s, s.toggleHomeRow(HomeRow.Phone))
    }

    @Test
    fun `home has a pinned apps section, empty to start`() {
        val home = items(SettingsCategory.Home)
        assertTrue(home.any { it is SettingItem.Label && it.title == "pinned apps" })
        assertTrue(home.any { it.key == "pinned_none" })
        assertTrue(home.any { it.key == "pinned_adding" && it.title == "pin an app" })
        // Ghost word and glow are about how home looks, so they moved to look.
        assertTrue(home.none { it.key == "ghost_word" || it.key == "glow" })
        assertTrue(items(SettingsCategory.Look).any { it.key == "ghost_word" })
        assertTrue(items(SettingsCategory.Look).any { it.key == "glow" })
    }

    @Test
    fun `permissions starts with the default home app row and a way to switch launchers`() {
        val home = items(SettingsCategory.Permissions)
        assertEquals(listOf("home_app_label", "default_home", "switch_home"), home.take(3).map { it.key })
        val row = home.filterIsInstance<SettingItem.Access>().first { it.key == "default_home" }
        assertTrue(!row.on)
        row.onTap()
        assertEquals(1, actions.askedForHome)
        // Searching "launcher" finds both rows.
        val hits = searchSettings("launcher", all()).map { it.item.key }
        assertTrue("default_home" in hits && "switch_home" in hits)
    }

    @Test
    fun `every category is split into labelled sections`() {
        // Each of these categories has small-caps headings, so it scans in groups.
        listOf(SettingsCategory.Home, SettingsCategory.Look, SettingsCategory.Music, SettingsCategory.Permissions, SettingsCategory.About).forEach { category ->
            assertTrue("$category has no sections", items(category).count { it is SettingItem.Label } >= 2)
        }
    }

    @Test
    fun `music opens with an offline section`() {
        val music = items(SettingsCategory.Music)
        assertEquals("music_offline_label", music.first().key)
        // Without plex, it says your own songs always work offline.
        assertEquals("music_offline", music[1].key)
    }
}
