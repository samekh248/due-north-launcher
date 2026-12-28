package app.duenorth.launcher.feature.settings

import androidx.compose.ui.graphics.Color
import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.IconColor
import app.duenorth.launcher.data.settings.Hand
import app.duenorth.launcher.data.settings.LauncherMode
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.Modes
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
    fun `home lists hidden apps, and says how to hide one when there are none`() {
        val home = items(SettingsCategory.Home)
        assertTrue(home.any { it.key == "hidden_label" })
        assertTrue(home.any { it.key == "hidden_none" })
        actions.settings = actions.settings.copy(hiddenApps = listOf("com.bank.app/.Main", "e/.F"))
        assertTrue(SettingsCategory.Home.summary(actions.settings, AccessState()).contains("2 hidden"))
    }

    @Test
    fun `tapping a toggle flips its setting`() {
        val reduceMotion = items(SettingsCategory.Accessibility).filterIsInstance<SettingItem.Toggle>().first { it.key == "reduce_motion" }
        reduceMotion.onFlip()
        assertTrue(actions.settings.reduceMotion)
    }

    @Test
    fun `matrix text starts off, flips on, and says why when reduce motion rests it`() {
        fun row() = items(SettingsCategory.Look).filterIsInstance<SettingItem.Toggle>().first { it.key == "matrix_text" }
        assertTrue(!row().on)
        row().onFlip()
        assertTrue(row().on)
        actions.settings = actions.settings.copy(reduceMotion = true)
        assertTrue("reduce motion" in row().sub)
        assertTrue(searchSettings("scramble", all()).any { it.item.key == "matrix_text" })
    }

    @Test
    fun `picking an accent applies it`() {
        val accent = items(SettingsCategory.Look).filterIsInstance<SettingItem.Swatches>().first { it.key == "accent" }
        accent.options.first { it.label == "teal" }.onPick()
        assertEquals("teal", actions.settings.accent.label)
    }

    @Test
    fun `a custom accent applies as you drag and is kept in your colours when the picker closes`() {
        val accent = items(SettingsCategory.Look).filterIsInstance<SettingItem.Swatches>().first { it.key == "accent" }
        val blue = AccentColor.custom(Color(0xFF3A7BFF))
        accent.onCustom(blue)
        assertEquals(blue, actions.settings.accent)
        assertEquals(emptyList<String>(), actions.settings.customColors) // not while dragging
        accent.onCustomDone(blue)
        assertEquals(listOf("#3a7bff"), actions.settings.customColors)
        assertEquals("system · custom #3a7bff", SettingsCategory.Look.summary(actions.settings, AccessState()))
        // Your colour now has its own swatch, picked, after the eight presets: in look and in every mode's accent.
        val again = items(SettingsCategory.Look).filterIsInstance<SettingItem.Swatches>().first { it.key == "accent" }
        assertEquals(AccentColor.presets.size + 1, again.options.size)
        assertTrue(again.options.last().selected)
        val icons = items(SettingsCategory.Look).filterIsInstance<SettingItem.Swatches>().first { it.key == "icon_color" }
        assertEquals("#3a7bff", icons.options.last().label)
    }

    @Test
    fun `a mode's accent starts with same as look`() {
        val modes = settingItems(
            SettingsCategory.Modes, actions.settings, AccessState(), null, actions,
            modes = ModeOptions(openId = Modes.EVERYDAY),
        )
        val accent = modes.filterIsInstance<SettingItem.Swatches>().first { it.key == "mode/everyday/accent" }
        assertEquals("same as look", accent.options.first().label)
        assertTrue(accent.options.first().selected)
        accent.options.first { it.label == "lime" }.onPick()
        assertEquals(AccentColor.Lime, Modes.find(actions.settings.modes, Modes.EVERYDAY).accent)
    }

    @Test
    fun `picking an icon colour applies it, with a preview right under it`() {
        val look = items(SettingsCategory.Look)
        val choice = look.filterIsInstance<SettingItem.Swatches>().first { it.key == "icon_color" }
        // Neutral first and selected on a new install (the spec's look), then the accent shades.
        assertEquals("neutral", choice.options.first().label)
        assertTrue(choice.options.first().selected && choice.options.first().color == null)
        assertEquals(IconColor.presets.size, choice.options.size)
        // The live preview sits straight after the swatches.
        assertEquals("icon_preview", look[look.indexOf(choice) + 1].key)

        choice.options.first { it.label == "cyan" }.onPick()
        assertEquals(IconColor(AccentColor.Cyan), actions.settings.iconColor)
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
        assertEquals("everyday · all rows on · status lines on", SettingsCategory.Home.summary(s, isHome))
        val trimmed = s.editMode { it.copy(hiddenHomeRows = setOf("Camera", "Maps"), pinnedApps = listOf("a/.A", "b/.B")) }
        assertEquals("everyday · 5 of 7 rows on · 2 pinned · status lines on", SettingsCategory.Home.summary(trimmed, isHome))
        // The mode you're in leads the modes summary.
        assertEquals("everyday now · 3 modes", SettingsCategory.Modes.summary(s, AccessState()))
        // Until Due North is the home app, the permissions summary says so first.
        assertEquals("not your home app yet · notifications + calendar", SettingsCategory.Permissions.summary(s, AccessState(true, true)))
        assertEquals("notifications + calendar", SettingsCategory.Permissions.summary(s, AccessState(true, true, defaultHome = true)))
        // Music offline mode leads the music summary when it's on.
        assertTrue(SettingsCategory.Music.summary(s.copy(plexOffline = true), AccessState()).startsWith("offline mode on"))
        assertEquals("system · orange · your photo", SettingsCategory.Look.summary(s.copy(backgroundImage = 1L), AccessState()))
    }

    @Test
    fun `every category opens on a section heading, and sections are never empty`() {
        SettingsCategory.entries.forEach { category ->
            val list = items(category)
            assertTrue("$category starts with a heading", list.first() is SettingItem.Label)
            list.zipWithNext().forEach { (a, b) ->
                assertTrue("$category: ${a.key} heads an empty section", !(a is SettingItem.Label && b is SettingItem.Label))
            }
            assertTrue("$category ends on a heading", list.last() !is SettingItem.Label)
        }
    }

    @Test
    fun `the settings list groups its categories`() {
        assertEquals(
            listOf(SettingsGroup.HomeAndMusic, SettingsGroup.LookAndFeel, SettingsGroup.PhoneAndApp),
            SettingsCategory.entries.map { it.group }.distinct(),
        )
        // Each group's categories sit together, so every group gets one heading.
        val groups = SettingsCategory.entries.map { it.group }
        assertEquals(groups.distinct().size, groups.zipWithNext().count { (a, b) -> a != b } + 1)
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
    fun `in everyday, every built-in row can be switched off except phone, messages and settings`() {
        val home = items(SettingsCategory.Home)
        val locked = home.filterIsInstance<SettingItem.Locked>().map { it.key }
        assertEquals(listOf("row/Phone", "row/Messages", "row/settings"), locked)
        val camera = home.filterIsInstance<SettingItem.Toggle>().first { it.key == "row/Camera" }
        assertTrue(camera.on)
        camera.onFlip()
        assertEquals(setOf("Camera"), actions.settings.hiddenHomeRows)
        assertEquals(HomeRow.entries - HomeRow.Timer - HomeRow.Camera, HomeRow.visible(actions.settings))
        // Search finds rows by what you'd want to do with them.
        assertTrue(searchSettings("hide camera", all()).any { it.item.key == "row/Camera" })
    }

    @Test
    fun `home screen edits the mode you're in, and can move on to another`() {
        val home = items(SettingsCategory.Home)
        assertEquals(listOf("editing_label", "editing_mode"), home.take(2).map { it.key })
        val editing = home[1] as SettingItem.Choice
        assertEquals(listOf("everyday", "workout", "music"), editing.options.map { it.label })
        assertTrue(editing.options.first().selected)
        // Switching a row off in workout leaves everyday alone.
        actions.settings = actions.settings.copy(activeModeId = Modes.WORKOUT)
        val music = items(SettingsCategory.Home).filterIsInstance<SettingItem.Toggle>().first { it.key == "row/Music" }
        music.onFlip()
        assertEquals(setOf("Music", "Camera", "Browser", "Calendar", "Maps"), actions.settings.hiddenHomeRows)
        assertEquals(emptySet<String>(), Modes.find(actions.settings.modes, Modes.EVERYDAY).hiddenHomeRows)
    }

    @Test
    fun `music mode stands in for music only`() {
        actions.settings = actions.settings.copy(activeModeId = Modes.MUSIC)
        assertTrue(actions.settings.musicOnly)
        assertEquals("music opens to music", SettingsCategory.Home.summary(actions.settings, AccessState(defaultHome = true)))
        assertTrue(searchSettings("workout", all()).any { it.item.key == "mode/workout" })
    }

    @Test
    fun `modes can be added, opened, made default and deleted`() {
        var open: String? = null
        fun modeItems() = settingItems(
            SettingsCategory.Modes, actions.settings, AccessState(), null, actions,
            modes = ModeOptions(openId = open, onOpen = { open = it }),
        )
        modeItems().first { it.key == "mode_add" }.let { (it as SettingItem.Action).onClick() }
        assertEquals(4, actions.settings.modes.size)
        assertEquals("my-1", open)
        // Its options are open: make it the default, then delete it.
        (modeItems().first { it.key == "mode/my-1/default" } as SettingItem.Toggle).onFlip()
        assertEquals("my-1", actions.settings.defaultModeId)
        (modeItems().first { it.key == "mode/my-1/delete" } as SettingItem.Action).onClick()
        assertEquals(3, actions.settings.modes.size)
        assertEquals(Modes.EVERYDAY, actions.settings.defaultModeId)
        // Built-in modes reset instead of deleting.
        open = Modes.WORKOUT
        assertTrue(modeItems().any { it.key == "mode/workout/reset" })
        assertTrue(modeItems().none { it.key == "mode/workout/delete" })
    }

    @Test
    fun `in everyday, phone and messages stay on even if a backup says they're hidden`() {
        val mode = LauncherMode(Modes.EVERYDAY, "everyday", hiddenHomeRows = setOf("Phone", "Messages", "Music"))
        assertEquals(HomeRow.entries - HomeRow.Timer - HomeRow.Music, HomeRow.visible(mode))
        assertEquals(mode, mode.toggleHomeRow(HomeRow.Phone))
    }

    @Test
    fun `other modes can hide phone, messages and music`() {
        val workout = LauncherMode(Modes.WORKOUT, "workout")
        val trimmed = workout.toggleHomeRow(HomeRow.Phone).toggleHomeRow(HomeRow.Messages).toggleHomeRow(HomeRow.Music)
        assertEquals(HomeRow.entries - HomeRow.Phone - HomeRow.Messages - HomeRow.Music, HomeRow.visible(trimmed))
        // And they come back.
        assertEquals(HomeRow.entries, HomeRow.visible(trimmed.toggleHomeRow(HomeRow.Phone).toggleHomeRow(HomeRow.Messages).toggleHomeRow(HomeRow.Music)))
    }

    @Test
    fun `the timer is on in workout out of the box, and off elsewhere until you switch it on`() {
        val workout = Modes.builtIns.first { it.id == Modes.WORKOUT }
        val everyday = Modes.builtIns.first { it.id == Modes.EVERYDAY }
        assertEquals(HomeRow.Timer, HomeRow.visible(workout).first())
        assertTrue(HomeRow.Timer !in HomeRow.visible(everyday))
        // A workout mode saved before the timer existed (no addedHomeRows) still gets it.
        assertTrue(HomeRow.Timer in HomeRow.visible(workout.copy(addedHomeRows = null)))
        // Switching it off in workout sticks; switching it on in everyday sticks.
        assertTrue(HomeRow.Timer !in HomeRow.visible(workout.toggleHomeRow(HomeRow.Timer)))
        assertTrue(HomeRow.Timer in HomeRow.visible(everyday.toggleHomeRow(HomeRow.Timer)))
        // Hiding it doesn't touch the usual hidden rows.
        assertEquals(workout.hiddenHomeRows, workout.toggleHomeRow(HomeRow.Timer).hiddenHomeRows)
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
