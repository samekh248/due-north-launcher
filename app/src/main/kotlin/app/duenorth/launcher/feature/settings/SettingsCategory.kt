package app.duenorth.launcher.feature.settings

import androidx.compose.ui.graphics.vector.ImageVector
import app.duenorth.launcher.BuildConfig
import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.IconColor
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.apps.QuickAccessList
import app.duenorth.launcher.data.apps.QuickAccessRepository
import app.duenorth.launcher.data.settings.Hand
import app.duenorth.launcher.data.settings.LauncherMode
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.ModeRoot
import app.duenorth.launcher.data.settings.SavedList
import app.duenorth.launcher.data.settings.TextSize
import app.duenorth.launcher.feature.home.HomeRow
import app.duenorth.launcher.feature.home.toggleHomeRow

/**
 * The settings list groups its categories under small-caps headings, with
 * clear space between groups:
 *
 *   HOME AND MUSIC     home screen · modes · music
 *   LOOK AND FEEL      look · accessibility
 *   PHONE AND APP      permissions · about
 */
enum class SettingsGroup(val label: String) {
    HomeAndMusic("home and music"),
    LookAndFeel("look and feel"),
    PhoneAndApp("phone and app"),
}

/** The seven settings categories (spec "Settings", plus modes), in list order. */
enum class SettingsCategory(val label: String, val icon: ImageVector, val group: SettingsGroup) {
    Home("home screen", DueNorthIcons.Home, SettingsGroup.HomeAndMusic),
    Modes("modes", DueNorthIcons.Modes, SettingsGroup.HomeAndMusic),
    Music("music", DueNorthIcons.Music, SettingsGroup.HomeAndMusic),
    Look("look", DueNorthIcons.Look, SettingsGroup.LookAndFeel),
    Accessibility("accessibility", DueNorthIcons.Accessibility, SettingsGroup.LookAndFeel),
    Permissions("permissions", DueNorthIcons.Privacy, SettingsGroup.PhoneAndApp),
    About("about", DueNorthIcons.About, SettingsGroup.PhoneAndApp),
}

/**
 * What settings › home › messaging apps shows: the apps you picked (in order)
 * and the apps you could add. Built by SettingsViewModel from the installed apps.
 *
 * @param adding true after "add a messenger": the apps you could add are listed
 * @param suggested apps that look like messengers (see AppsRepository.messengerPackages)
 * @param others every other app, only filled in after "show every app"
 */
data class MessagingOptions(
    val chosen: List<LaunchableApp> = emptyList(),
    val adding: Boolean = false,
    val onToggleAdding: () -> Unit = {},
    val suggested: List<LaunchableApp> = emptyList(),
    val others: List<LaunchableApp> = emptyList(),
    val showingAll: Boolean = false,
    val onToggleShowAll: () -> Unit = {},
)

/**
 * What settings › home › pinned apps shows: your pinned apps (in order) and,
 * after "pin an app", every other installed app A–Z.
 */
data class PinnedOptions(
    val chosen: List<LaunchableApp> = emptyList(),
    val adding: Boolean = false,
    val onToggleAdding: () -> Unit = {},
    /** Only filled in while [adding]. */
    val addable: List<LaunchableApp> = emptyList(),
)

/**
 * What settings › home › quick access shows: your shortcuts (in order)
 * and, after "add an app", every other installed app A–Z.
 */
data class ArrowShortcutOptions(
    val chosen: List<LaunchableApp> = emptyList(),
    val adding: Boolean = false,
    val onToggleAdding: () -> Unit = {},
    /** Only filled in while [adding]. */
    val addable: List<LaunchableApp> = emptyList(),
)

/**
 * Which modes settings is working on. Built by SettingsViewModel.
 *
 * @param editingId settings › home screen: whose home you're changing. null = the mode you're in.
 * @param onEdit "editing workout · tap for another mode" moves this on.
 * @param openId settings › modes: the mode whose options are showing (one at a time).
 * @param onOpen opens a mode's options, or closes them with null.
 */
data class ModeOptions(
    val editingId: String? = null,
    val onEdit: (String) -> Unit = {},
    val openId: String? = null,
    val onOpen: (String?) -> Unit = {},
)

/**
 * Things the system decides, not us: which optional data sources the user has
 * allowed, and whether Due North is the phone's home app. Re-read on resume.
 */
data class AccessState(
    val notifications: Boolean = false,
    val calendar: Boolean = false,
    /** Pressing Home opens Due North (see data/apps/DefaultLauncher.kt). */
    val defaultHome: Boolean = false,
)

/*
 * Every setting, as plain data. Screens draw these; search filters them.
 *
 *   SettingItem
 *   ├─ Toggle      status lines ............ on      (tap flips, instantly)
 *   ├─ Access      default home app ........ off     (tap asks the system)
 *   ├─ Locked      works offline ........... always  (a guarantee, not a switch)
 *   ├─ Choice      MODE   system  dark  light        (pick one word)
 *   ├─ IconPreview ♪ ☎ ✉ ◎ ▦ ⚙                       (home's icons, in the colour you picked)
 *   ├─ Info        0 bytes sent                      (just a fact)
 *   ├─ Action      backup layout                     (does something)
 *   ├─ TextEntry   scrolling text  good morning|     (you type it, saved as you go)
 *   ├─ Expandable  open source licences ▸ list       (opens in place: no extra depth)
 *   ├─ Label       MESSAGING APPS · 2                (a small-caps heading)
 *   ├─ PickedApp   1 [icon] signal       ↑  remove   (one of your messengers or pinned apps)
 *   └─ AddApp        [icon] telegram          add    (one you could add)
 */
sealed interface SettingItem {
    /** Stable id, used as the list key. */
    val key: String
    val title: String
    /** Words search should match besides the title. */
    val searchText: String

    /** [extraSearch]: words search should also match that the screen doesn't show (e.g. "hide"). */
    data class Toggle(
        override val key: String,
        override val title: String,
        val sub: String,
        val on: Boolean,
        val extraSearch: String = "",
        val onFlip: () -> Unit,
    ) : SettingItem {
        override val searchText get() = "$sub $extraSearch"
    }

    data class Access(
        override val key: String,
        override val title: String,
        val sub: String,
        val on: Boolean,
        val onTap: () -> Unit,
        val extraSearch: String = "",
    ) : SettingItem {
        override val searchText get() = "$sub $extraSearch"
    }

    data class Locked(override val key: String, override val title: String, val sub: String, val extraSearch: String = "") : SettingItem {
        override val searchText get() = "$sub $extraSearch"
    }

    /** Pick one word: [title] (and an optional [sub] line), then the words. */
    data class Choice(
        override val key: String,
        override val title: String,
        val options: List<Option>,
        val sub: String = "",
    ) : SettingItem {
        override val searchText get() = sub + " " + options.joinToString(" ") { it.label }

        data class Option(val label: String, val selected: Boolean, val onPick: () -> Unit)
    }

    /**
     * Pick a colour: round swatches, then "custom colour", which opens a
     * picker in place (see ColorSwatches.kt).
     *
     *   accent
     *   orange · applies instantly                      ← [sub], accent: it's data
     *   ◉ ● ● ● ● ● ● ●  ● ●  (+)
     *   presets          yours  custom colour
     *
     * Every colour setting uses this: look's accent and icons, and each mode's accent.
     */
    data class Swatches(
        override val key: String,
        override val title: String,
        val sub: String,
        val options: List<Swatch>,
        /** The colour in use now: where the custom picker starts. */
        val current: AccentColor?,
        /** The custom picker moved: apply this colour (live, as you drag). */
        val onCustom: (AccentColor) -> Unit,
        /** The custom picker closed on a new colour: keep it in "your colours". */
        val onCustomDone: (AccentColor) -> Unit,
        val extraSearch: String = "",
    ) : SettingItem {
        override val searchText get() = "$sub ${options.joinToString(" ") { it.label }} colour color custom $extraSearch"

        /** One swatch. [color] null = neutral: drawn in the text colour. */
        data class Swatch(val label: String, val color: AccentColor?, val selected: Boolean, val onPick: () -> Unit)
    }

    /**
     * A strip of home's icons, drawn in the icon colour you picked, right under
     * the icon swatches. The colour comes from the theme, so it cross-fades the
     * moment you tap a swatch: you see the change without leaving settings.
     */
    data class IconPreview(override val key: String, override val title: String) : SettingItem {
        override val searchText get() = ""
    }

    data class Info(override val key: String, override val title: String, val sub: String) : SettingItem {
        override val searchText get() = sub
    }

    data class Action(
        override val key: String,
        override val title: String,
        val sub: String,
        val onClick: () -> Unit,
        val extraSearch: String = "",
    ) : SettingItem {
        override val searchText get() = "$sub $extraSearch"
    }

    data class Expandable(override val key: String, override val title: String, val sub: String, val lines: List<String>) : SettingItem {
        override val searchText get() = sub + " " + lines.joinToString(" ")
    }

    /** Something you type, saved as you go (see TextEntryRow). */
    data class TextEntry(
        override val key: String,
        override val title: String,
        val sub: String,
        val value: String,
        val placeholder: String,
        val maxLength: Int,
        val onChange: (String) -> Unit,
        val extraSearch: String = "",
    ) : SettingItem {
        override val searchText get() = "$sub $extraSearch"
    }

    /** A small-caps heading inside a category. Search skips these. */
    data class Label(override val key: String, override val title: String) : SettingItem {
        override val searchText get() = ""
    }

    /**
     * One of your messengers or pinned apps: [position] is its place on home (1 = top),
     * or null for a list with no order (hidden apps).
     * [searchWords] says which list it's in, so searching "pinned" finds it.
     */
    data class PickedApp(
        override val key: String,
        val app: LaunchableApp,
        val position: Int?,
        val onMoveUp: (() -> Unit)?,
        val onRemove: () -> Unit,
        val searchWords: String,
        /** The word that takes it off the list: "remove" for messengers, "unpin" for pins. */
        val removeWord: String = "remove",
    ) : SettingItem {
        override val title get() = app.label.lowercase()
        override val searchText get() = searchWords
    }

    /** An app you could add: as a messenger ("add") or to home ("pin"). */
    data class AddApp(
        override val key: String,
        val app: LaunchableApp,
        val onAdd: () -> Unit,
        val searchWords: String,
        val addWord: String = "add",
    ) : SettingItem {
        override val title get() = app.label.lowercase()
        override val searchText get() = searchWords
    }
}

/** What settings rows can ask the app to do. Implemented by the screen + ViewModel. */
interface SettingsActions {
    fun update(transform: (LauncherSettings) -> LauncherSettings)
    fun requestNotificationAccess()
    fun requestCalendarAccess()
    /** Ask to become the home app (or, if we already are, open the page to change it). */
    fun requestDefaultHome()
    /** Open Android's home-app picker, to switch to any launcher. */
    fun chooseHomeApp()
    fun backup()
    fun restore()
    fun chooseBackground()
    fun clearBackground()
}

/** Open-source parts we ship, for settings › about › licences. */
val Licences = listOf(
    "outfit · sil open font licence 1.1",
    "inter · sil open font licence 1.1",
    "kanit · sil open font licence 1.1",
    "jetpack compose & androidx · apache 2.0",
    "kotlin & kotlinx · apache 2.0",
    "haze (blur) · apache 2.0",
    "media3 (exoplayer) · apache 2.0",
    "album art · cover art archive & musicbrainz",
    "lyrics · lrclib.net",
)

/** The accent status line under each category on the settings list. */
fun SettingsCategory.summary(s: LauncherSettings, access: AccessState): String = when (this) {
    SettingsCategory.Home -> if (s.musicOnly) "${s.mode.name} opens to music" else listOfNotNull(
        s.mode.name.takeIf { s.modes.size > 1 },
        // Rows that start off (the timer) are counted on their own, so "all rows on" still means the usual ones.
        HomeRow.visible(s).count { !it.startsOff }.let { on -> if (on == RegularRows) "all rows on" else "$on of $RegularRows rows on" },
        "timer on".takeIf { HomeRow.Timer.isOnIn(s.mode) },
        s.pinnedApps.size.takeIf { it > 0 }?.let { "$it pinned" },
        "quick access off".takeUnless { s.arrowShortcutsOn },
        s.messagingApps.size.takeIf { it > 1 }?.let { "$it messengers" },
        s.hiddenApps.size.takeIf { it > 0 }?.let { "$it hidden" },
        "status lines ${onOff(s.showStatusLines)}",
    ).joinToString(" · ")
    SettingsCategory.Modes -> listOfNotNull(
        "${s.mode.name} now",
        s.modes.firstOrNull { it.id == s.defaultModeId }?.takeIf { it.id != s.activeModeId }?.let { "default ${it.name}" },
        "${s.modes.size} modes",
    ).joinToString(" · ")
    SettingsCategory.Look -> listOfNotNull(
        s.themeMode.label,
        s.accent.label.let { if (s.accent.isCustom) "custom $it" else it },
        "${s.iconColor.label} icons".takeIf { s.iconColor != IconColor.Neutral },
        "your photo".takeIf { s.backgroundImage != 0L },
    )
        .joinToString(" · ")
    SettingsCategory.Permissions -> listOfNotNull(
        "not your home app yet".takeUnless { access.defaultHome },
        when {
            access.notifications && access.calendar -> "notifications + calendar"
            access.notifications -> "notifications only"
            access.calendar -> "calendar only"
            else -> "no permissions"
        },
    ).joinToString(" · ")
    SettingsCategory.Music -> listOfNotNull(
        // Offline mode leads, so you can see it's on without opening music.
        "offline mode on".takeIf { s.plexOffline },
        if (s.musicOnHome) "now playing on home" else "hidden from home",
        when {
            s.onlineAlbumArt && s.onlineLyrics -> "art + lyrics online"
            s.onlineAlbumArt -> "art online"
            s.onlineLyrics -> "lyrics online"
            else -> "fully offline"
        },
    ).joinToString(" · ")
    SettingsCategory.Accessibility -> buildList {
        add("${s.textSize.label} text")
        add("motion ${if (s.reduceMotion) "reduced" else "full"}")
        if (s.highContrast) add("high contrast")
        if (s.hand.oneHanded) add("${s.hand.label} hand")
    }.joinToString(" · ")
    SettingsCategory.About -> "version ${BuildConfig.VERSION_NAME} · licences"
}

/**
 * Room for a pasted paragraph. Home shows it all on one scrolling line
 * (line breaks become spaces), so very long text takes a while to pass.
 */
const val MARQUEE_MAX_LENGTH = 500

internal fun onOff(value: Boolean) = if (value) "on" else "off"

/**
 * What each category contains. Adding a setting = one entry here + one field
 * in LauncherSettings (+ its key in SettingsRepository and SettingsCodec).
 */
fun settingItems(
    category: SettingsCategory,
    s: LauncherSettings,
    access: AccessState,
    backupStatus: String?,
    actions: SettingsActions,
    backgroundStatus: String? = null,
    messaging: MessagingOptions = MessagingOptions(),
    pinned: PinnedOptions = PinnedOptions(),
    shortcuts: ArrowShortcutOptions = ArrowShortcutOptions(),
    music: MusicOptions = MusicOptions(),
    modes: ModeOptions = ModeOptions(),
    hidden: List<LaunchableApp> = emptyList(),
): List<SettingItem> {
    val update = actions::update
    fun toggle(key: String, title: String, sub: String, on: Boolean, flip: (LauncherSettings) -> LauncherSettings) =
        SettingItem.Toggle(key, title, sub, on) { update(flip) }

    return when (category) {
        // What's on home, in the order it appears there: rows, then pins, then how messages opens.
        // (How home *looks*, like the ghost word and glow, lives in look.)
        // Rows, pins and quick access belong to a mode: the one at the top ("editing workout").
        SettingsCategory.Home -> homeScreenItems(s, modes, access, actions, messaging, pinned, shortcuts, hidden)
        SettingsCategory.Modes -> modeItems(s, modes, update)
        // Look, in five sections: THEME, COLOUR, BACKGROUND, TITLE, WORDS ON HOME.
        SettingsCategory.Look -> lookItems(s, actions, backgroundStatus)
        // Permissions: what Android lets due north do, and what due north promises never to do.
        SettingsCategory.Permissions -> homeAppItems(access, actions) + listOf(
            SettingItem.Label("access_label", "access"),
            SettingItem.Access(
                "notification_access", "notification access",
                "missed calls, new messages, now playing and proton calendar reminders. read on the phone, never stored",
                access.notifications, actions::requestNotificationAccess,
            ),
            SettingItem.Access(
                "calendar_access", "calendar",
                "today's events from every calendar synced to the phone",
                access.calendar, actions::requestCalendarAccess,
            ),
            SettingItem.Label("guarantees_label", "guarantees"),
            SettingItem.Locked(
                "offline", "works offline",
                "everything works without internet. only album art and lyrics look-ups (just names, each with a switch in music) and your plex server, if you sign in, go online",
                extraSearch = "internet network",
            ),
            SettingItem.Locked("analytics", "no analytics", "due north collects nothing, ever"),
        )
        SettingsCategory.Music -> musicItems(s, music, update)
        SettingsCategory.Accessibility -> listOf(
            SettingItem.Label("layout_label", "layout"),
            SettingItem.Choice(
                key = "hand",
                title = "one-handed",
                sub = "keeps every tap within thumb reach",
                options = Hand.entries.map { hand ->
                    SettingItem.Choice.Option(hand.label, hand == s.hand) { update { it.copy(hand = hand) } }
                },
            ),
            SettingItem.Choice(
                key = "text_size",
                title = "text size",
                sub = "try it, the list resizes",
                options = TextSize.entries.map { size ->
                    SettingItem.Choice.Option(size.label, size == s.textSize) { update { it.copy(textSize = size) } }
                },
            ),
            SettingItem.Label("comfort_label", "motion and contrast"),
            toggle("reduce_motion", "reduce motion", "cross-fades only: no drift, tilt or slides", s.reduceMotion) {
                it.copy(reduceMotion = !it.reduceMotion)
            },
            toggle("high_contrast", "high contrast", "solid surfaces, no glass, stronger text", s.highContrast) {
                it.copy(highContrast = !it.highContrast)
            },
        )
        SettingsCategory.About -> listOf(
            SettingItem.Label("version_label", "this phone"),
            SettingItem.Info("version", "due north ${BuildConfig.VERSION_NAME}", "home and settings"),
            SettingItem.Info("bytes", "0 bytes sent", "ever. due north has no internet permission"),
            SettingItem.Label("backup_label", "backup"),
            SettingItem.Action("backup", "backup layout", backupStatus ?: "save settings to a file you keep", actions::backup),
            SettingItem.Action("restore", "restore from backup", "load a saved file. applies instantly", actions::restore),
            SettingItem.Label("licences_label", "credits"),
            SettingItem.Expandable("licences", "open source licences", "fonts and libraries used", Licences),
        )
    }
}

/*
 * settings › home screen, top to bottom. Each row is its own list item, so when you
 * move an app up, the rows slide past each other (animateItem), and opening a
 * picker fades its apps in under the word you tapped.
 *
 *   MODE                                    (only with 2+ modes)
 *   editing  everyday  workout  music
 *   ─────
 *   ROWS ON HOME
 *   music ......................... on      tap to hide it from home
 *   phone ......................... always  calls and texts can't be hidden
 *   messages ...................... always
 *   camera, browser, calendar, maps  on
 *   settings ...................... always
 *   ─────
 *   PINNED APPS · 2
 *   1  spotify          ↑  unpin
 *   2  notion           ↑  unpin
 *   pin an app ▸                            opens every app, A–Z, with "pin"
 *   QUICK ACCESS · 3 OF 6
 *   hold the arrow ................ on
 *   1  camera           ↑  remove
 *   add an app ▸                            opens every app, A–Z, with "add"
 *   ─────
 *   EVERY MODE
 *   status lines .................. on
 *   ─────
 *   MESSAGING APPS · 2
 *   1  signal           ↑  remove
 *   add a messenger ▸                       opens suggestions + "show every app"
 */

/**
 * The top of settings › permissions: is Due North what pressing Home opens?
 *
 *   HOME APP
 *   default home app .............. on / off   off: asks Android to make it so
 *   switch home app ▸                          Android's picker: any launcher
 */
private fun homeAppItems(access: AccessState, actions: SettingsActions): List<SettingItem> {
    val words = "default launcher home screen app"
    return listOf(
        SettingItem.Label("home_app_label", "home app"),
        SettingItem.Access(
            "default_home",
            "default home app",
            if (access.defaultHome) "pressing home opens due north" else "pressing home opens another launcher · tap to switch",
            access.defaultHome,
            actions::requestDefaultHome,
            extraSearch = words,
        ),
        SettingItem.Action(
            "switch_home",
            "switch home app",
            "pick any launcher in android settings",
            actions::chooseHomeApp,
            extraSearch = words,
        ),
    )
}

/** Words that make search find a home row, whichever row it is. */
private const val HOME_ROW_SEARCH = "rows on home show hide menu"

/** settings › home screen, for the mode being edited (see [ModeOptions.editingId]). */
private fun homeScreenItems(
    s: LauncherSettings,
    modes: ModeOptions,
    access: AccessState,
    actions: SettingsActions,
    messaging: MessagingOptions,
    pinned: PinnedOptions,
    shortcuts: ArrowShortcutOptions,
    hidden: List<LaunchableApp>,
): List<SettingItem> {
    val mode = s.modeOrActive(modes.editingId)
    val update: ((LauncherSettings) -> LauncherSettings) -> Unit = { change -> actions.update(change) }
    val updateMode: ((LauncherMode) -> LauncherMode) -> Unit = { change -> actions.update { it.editMode(mode.id, change) } }
    return editingModeItems(s, mode, modes) +
        homeRowItems(mode, messaging.chosen.size, updateMode) +
        pinnedItems(pinned, access, actions, updateMode) +
        arrowShortcutItems(mode, shortcuts, updateMode) +
        everyModeItems(s, update) +
        messagingItems(messaging, update) +
        hiddenAppItems(hidden, update)
}

/**
 * settings › home › hidden apps: the apps you've hidden from all apps, A–Z,
 * each with "unhide". Shared by every mode. You hide one from all apps itself
 * (press and hold › hide from all apps), so there's no "add" here.
 */
private fun hiddenAppItems(
    hidden: List<LaunchableApp>,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
): List<SettingItem> = buildList {
    val words = "hidden apps hide unhide all apps private"
    add(SettingItem.Label("hidden_label", if (hidden.isEmpty()) "hidden apps" else "hidden apps · ${hidden.size}"))
    if (hidden.isEmpty()) {
        add(SettingItem.Info("hidden_none", "nothing hidden", "press and hold any app in all apps to hide it"))
    }
    hidden.forEach { app ->
        val key = app.settingsKey
        add(
            SettingItem.PickedApp(
                key = "hidden/$key",
                app = app,
                position = null,
                onMoveUp = null,
                onRemove = { update { it.copy(hiddenApps = SavedList.remove(it.hiddenApps, key)) } },
                searchWords = words,
                removeWord = "unhide",
            ),
        )
    }
}

/**
 * The top of settings › home screen: whose home you're changing.
 *
 *   MODE
 *   editing
 *   everyday  workout  music          ← tap one to edit its home
 *   the mode you're in
 *
 * It starts on the mode you're in, so "what you see is what you edit".
 * With only one mode there's nothing to pick, so the section is left out.
 */
private fun editingModeItems(s: LauncherSettings, mode: LauncherMode, modes: ModeOptions): List<SettingItem> = buildList {
    if (s.modes.size > 1) {
        add(SettingItem.Label("editing_label", "mode"))
        add(
            SettingItem.Choice(
                key = "editing_mode",
                title = "editing",
                sub = if (mode.id == s.activeModeId) "the mode you're in · pick another to change its home"
                else "you're in ${s.mode.name} · changes here apply to ${mode.name}",
                options = s.modes.map { m ->
                    SettingItem.Choice.Option(m.name.ifBlank { "unnamed" }, m.id == mode.id) { modes.onEdit(m.id) }
                },
            ),
        )
    }
    if (mode.opensTo == ModeRoot.Music) {
        add(SettingItem.Info("editing_music", "${mode.name} opens to the music hub", "its rows show here if you switch it to open home (settings › modes)"))
    }
}

private fun homeRowItems(
    mode: LauncherMode,
    messengerCount: Int,
    updateMode: ((LauncherMode) -> LauncherMode) -> Unit,
): List<SettingItem> = buildList {
    add(SettingItem.Label("rows_label", "rows on home"))
    HomeRow.entries.forEach { row ->
        val key = "row/${row.name}"
        if (row.lockedIn(mode)) {
            add(SettingItem.Locked(key, row.label, row.alwaysOnReason(messengerCount), HOME_ROW_SEARCH))
        } else {
            val on = row.isOnIn(mode)
            val sub = if (row.essential) row.otherModeReason(messengerCount) else row.description
            add(SettingItem.Toggle(key, row.label, sub, on, HOME_ROW_SEARCH) { updateMode { it.toggleHomeRow(row) } })
        }
    }
    // Settings left home for quick access; it only comes back when quick access is off.
    add(
        SettingItem.Locked(
            "row/settings",
            "settings",
            if (mode.quickAccessOn) "in quick access and all apps" else "the last row while quick access is off",
            HOME_ROW_SEARCH,
        ),
    )
}

/** Home settings every mode shares, after the ones for the mode you're editing. */
private fun everyModeItems(
    s: LauncherSettings,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
): List<SettingItem> = listOf(
    SettingItem.Label("every_mode_label", if (s.modes.size > 1) "every mode" else "status"),
    SettingItem.Toggle("status_lines", "status lines", "one line of live data under each row", s.showStatusLines) {
        update { it.copy(showStatusLines = !it.showStatusLines) }
    },
)

/** How many rows are on out of the box (everything but the start-off ones, like the timer). */
private val RegularRows = HomeRow.entries.count { !it.startsOff }

/** What each built-in row does, as the line under its switch. */
private val HomeRow.description: String
    get() = when (this) {
        HomeRow.Music -> "opens the player · now playing and controls"
        HomeRow.Camera -> "your default camera · torch and in-use state"
        HomeRow.Browser -> "your default browser"
        HomeRow.Calendar -> "today's events and your next alarm"
        HomeRow.Maps -> "your default maps app"
        HomeRow.Timer -> "a workout clock · emom, amrap, tabata and more"
        HomeRow.Phone, HomeRow.Messages -> ""
    }

/** Phone and messages outside everyday: what they do, and that everyday keeps them. */
private fun HomeRow.otherModeReason(messengerCount: Int): String = when (this) {
    HomeRow.Phone -> "missed calls show here · always on in everyday"
    HomeRow.Messages -> when (messengerCount) {
        0 -> "opens your default texting app · always on in everyday"
        1 -> "opens your messenger · always on in everyday"
        else -> "unfolds your $messengerCount messengers · always on in everyday"
    }
    else -> ""
}

/** Why phone and messages can't be switched off in everyday, plus what messages does right now. */
private fun HomeRow.alwaysOnReason(messengerCount: Int): String = when (this) {
    HomeRow.Phone -> "a phone can always call · missed calls show here"
    HomeRow.Messages -> when (messengerCount) {
        0 -> "a phone can always text · opens your default texting app"
        1 -> "a phone can always text · opens your messenger"
        else -> "a phone can always text · unfolds your $messengerCount messengers"
    }
    else -> ""
}

/** settings › home › pinned apps: your pins, then (after "pin an app") every other app. */
private fun pinnedItems(
    pinned: PinnedOptions,
    access: AccessState,
    actions: SettingsActions,
    updateMode: ((LauncherMode) -> LauncherMode) -> Unit,
): List<SettingItem> = buildList {
    val words = "pinned apps pin home shortcut"
    val chosen = pinned.chosen
    add(SettingItem.Label("pinned_label", if (chosen.isEmpty()) "pinned apps" else "pinned apps · ${chosen.size}"))
    // A pinned app's status line comes from its notifications: say so where you'd look for it.
    if (chosen.isNotEmpty() && !access.notifications) {
        add(
            SettingItem.Access(
                "pinned_notification_access", "show their notifications",
                "turn on notification access to see each app's count and newest message on home",
                on = false, onTap = actions::requestNotificationAccess,
            ),
        )
    }
    if (chosen.isEmpty()) {
        add(SettingItem.Info("pinned_none", "nothing pinned yet", "pin any app as its own row, above settings"))
    }
    chosen.forEachIndexed { index, app ->
        val key = app.settingsKey
        add(
            SettingItem.PickedApp(
                key = "pinned/$key",
                app = app,
                position = index + 1,
                onMoveUp = if (index == 0) null else ({ updateMode { it.copy(pinnedApps = SavedList.moveUp(it.pinnedApps, key)) } }),
                onRemove = { updateMode { it.copy(pinnedApps = SavedList.remove(it.pinnedApps, key)) } },
                searchWords = words,
                removeWord = "unpin",
            ),
        )
    }
    add(
        SettingItem.Action(
            "pinned_adding",
            if (pinned.adding) "done pinning" else "pin an app",
            if (pinned.adding) "hide the list of apps" else "or press and hold any app in all apps",
            pinned.onToggleAdding,
        ),
    )
    pinned.addable.forEach { app ->
        add(
            SettingItem.AddApp(
                key = "pinned_add/${app.settingsKey}",
                app = app,
                onAdd = { updateMode { it.copy(pinnedApps = SavedList.add(it.pinnedApps, app.settingsKey)) } },
                searchWords = words,
                addWord = "pin",
            ),
        )
    }
}

/**
 * settings › home › quick access: hold the arrow on home and these bloom
 * out around it (ArrowMenu.kt). Slot 1 sits nearest your thumb. The same
 * list you change from any app's press-and-hold menu.
 */
private fun arrowShortcutItems(
    mode: LauncherMode,
    shortcuts: ArrowShortcutOptions,
    updateMode: ((LauncherMode) -> LauncherMode) -> Unit,
): List<SettingItem> = buildList {
    val words = "quick access arrow shortcuts hold press long radial menu launch"
    // The arc's last bubble is always settings, so apps get one fewer.
    val max = QuickAccessRepository.MAX
    val chosen = shortcuts.chosen
    add(SettingItem.Label("arrow_label", if (chosen.isEmpty()) "quick access" else "quick access · ${chosen.size} of $max"))
    add(
        SettingItem.Toggle(
            "arrow_on", "hold the arrow",
            "press and hold the arrow on home, slide onto an app, let go to open it. settings is always the last one. off puts settings back on home",
            mode.quickAccessOn, words,
        ) { updateMode { it.copy(quickAccessOn = !it.quickAccessOn) } },
    )
    if (!mode.quickAccessOn) return@buildList
    // A music mode's quick access holds music, picked from the music hub's menus.
    if (mode.opensTo == ModeRoot.Music) {
        add(SettingItem.Info("arrow_music", "your albums, artists and playlists", "press and hold one in the music hub to add it"))
        return@buildList
    }
    if (!QuickAccessList.isChosen(mode.quickAccess)) {
        add(SettingItem.Info("arrow_defaults", "your default apps for now", "camera, maps, calendar, browser and music, until you add your own"))
    } else if (chosen.isEmpty()) {
        add(SettingItem.Info("arrow_none", "nothing in quick access", "add apps here, or press and hold one in all apps"))
    }
    chosen.forEachIndexed { index, app ->
        val key = app.settingsKey
        add(
            SettingItem.PickedApp(
                key = "arrow/$key",
                app = app,
                position = index + 1,
                onMoveUp = if (index == 0) null else ({ updateMode { it.copy(quickAccess = SavedList.moveUp(it.quickAccess, key)) } }),
                onRemove = { updateMode { it.copy(quickAccess = QuickAccessList.remove(it.quickAccess, key)) } },
                searchWords = words,
            ),
        )
    }
    val full = chosen.size >= max
    add(
        SettingItem.Action(
            "arrow_adding",
            when {
                shortcuts.adding -> "done adding"
                full -> "all $max in use"
                else -> "add an app"
            },
            when {
                shortcuts.adding -> "hide the list of apps"
                full -> "remove one to add another"
                else -> "up to $max, in the order they go round the arrow. or press and hold any app"
            },
            shortcuts.onToggleAdding,
        ),
    )
    if (full) return@buildList
    shortcuts.addable.forEach { app ->
        add(
            SettingItem.AddApp(
                key = "arrow_add/${app.settingsKey}",
                app = app,
                onAdd = { updateMode { it.copy(quickAccess = QuickAccessList.add(it.quickAccess, app.settingsKey, max)) } },
                searchWords = words,
            ),
        )
    }
}

/** settings › home › messaging apps: your messengers, then (after "add a messenger") ones you could add. */
private fun messagingItems(
    messaging: MessagingOptions,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
): List<SettingItem> = buildList {
    val words = "messaging apps messages messenger"
    val chosen = messaging.chosen
    // Messengers are shared by every mode, so they come after "every mode".
    add(SettingItem.Label("messaging_label", if (chosen.isEmpty()) "messaging apps" else "messaging apps · ${chosen.size}"))
    when (chosen.size) {
        0 -> add(SettingItem.Info("messaging_default", "your default texting app", "messages opens it. add apps to choose between them"))
        1 -> add(SettingItem.Info("messaging_one", "opens straight away", "add another and messages unfolds to show them all"))
    }
    chosen.forEachIndexed { index, app ->
        val key = app.settingsKey
        add(
            SettingItem.PickedApp(
                key = "messaging_picked/$key",
                app = app,
                position = index + 1,
                onMoveUp = if (index == 0) null else ({ update { it.copy(messagingApps = SavedList.moveUp(it.messagingApps, key)) } }),
                onRemove = { update { it.copy(messagingApps = SavedList.remove(it.messagingApps, key)) } },
                searchWords = words,
            ),
        )
    }
    add(
        SettingItem.Action(
            "messaging_adding",
            if (messaging.adding) "done adding" else "add a messenger",
            if (messaging.adding) "hide the list of apps" else "signal, whatsapp, telegram and more",
            messaging.onToggleAdding,
        ),
    )
    if (!messaging.adding) return@buildList
    fun addRow(app: LaunchableApp) = SettingItem.AddApp(
        key = "messaging_add/${app.settingsKey}",
        app = app,
        onAdd = { update { it.copy(messagingApps = SavedList.add(it.messagingApps, app.settingsKey)) } },
        searchWords = words,
    )
    (messaging.suggested + messaging.others).forEach { add(addRow(it)) }
    add(
        SettingItem.Action(
            "messaging_show_all",
            if (messaging.showingAll) "show fewer apps" else "show every app",
            if (messaging.showingAll) "back to just messengers" else "for a messenger that isn't listed",
            messaging.onToggleShowAll,
        ),
    )
}

/** One search hit, with the category it lives in (shown as a small-caps label). */
data class SettingSearchHit(val category: SettingsCategory, val item: SettingItem)

/**
 * Settings search: every word of the query must appear in the item's title,
 * description, options or category name. Empty query → nothing (the screen
 * shows a hint instead of all 20-odd settings).
 */
fun searchSettings(query: String, all: List<Pair<SettingsCategory, List<SettingItem>>>): List<SettingSearchHit> {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return all.flatMap { (category, items) ->
        items.filter { item ->
            if (item is SettingItem.Label) return@filter false
            val haystack = "${item.title} ${item.searchText} ${category.label}".lowercase()
            words.all { it in haystack }
        }.map { SettingSearchHit(category, it) }
    }
}
