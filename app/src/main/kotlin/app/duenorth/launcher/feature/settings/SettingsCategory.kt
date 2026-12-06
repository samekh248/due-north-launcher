package app.duenorth.launcher.feature.settings

import androidx.compose.ui.graphics.vector.ImageVector
import app.duenorth.launcher.BuildConfig
import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.settings.GlassStrength
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.Hand
import app.duenorth.launcher.data.settings.TextSize
import app.duenorth.launcher.data.settings.ThemeMode
import app.duenorth.launcher.feature.home.PinnedItem

/** The six settings categories (spec "Settings"). */
enum class SettingsCategory(val label: String, val icon: ImageVector) {
    Home("home", DueNorthIcons.Home),
    Look("look", DueNorthIcons.Look),
    Privacy("privacy", DueNorthIcons.Privacy),
    Music("music", DueNorthIcons.Music),
    Accessibility("accessibility", DueNorthIcons.Accessibility),
    About("about", DueNorthIcons.About),
}

/** Which optional data sources the user has allowed. Checked by the system, re-read on resume. */
data class AccessState(val notifications: Boolean = false, val calendar: Boolean = false)

/*
 * Every setting, as plain data. Screens draw these; search filters them.
 *
 *   SettingItem
 *   ├─ Toggle      status lines ............ on      (tap flips, instantly)
 *   ├─ Access      notification access ..... off     (tap asks the system)
 *   ├─ Locked      works offline ........... always  (a guarantee, not a switch)
 *   ├─ Choice      MODE   dark  light                (pick one word)
 *   ├─ Info        0 bytes sent                      (just a fact)
 *   ├─ Action      backup layout                     (does something)
 *   └─ Expandable  open source licences ▸ list       (opens in place: no extra depth)
 */
sealed interface SettingItem {
    /** Stable id, used as the list key. */
    val key: String
    val title: String
    /** Words search should match besides the title. */
    val searchText: String

    data class Toggle(override val key: String, override val title: String, val sub: String, val on: Boolean, val onFlip: () -> Unit) : SettingItem {
        override val searchText get() = sub
    }

    data class Access(override val key: String, override val title: String, val sub: String, val on: Boolean, val onTap: () -> Unit) : SettingItem {
        override val searchText get() = sub
    }

    data class Locked(override val key: String, override val title: String, val sub: String) : SettingItem {
        override val searchText get() = sub
    }

    data class Choice(override val key: String, override val title: String, val options: List<Option>, val swatches: Boolean = false) : SettingItem {
        override val searchText get() = options.joinToString(" ") { it.label }

        /** [accent] set → the word is drawn in that accent (the swatches preview themselves). */
        data class Option(val label: String, val selected: Boolean, val accent: AccentColor? = null, val onPick: () -> Unit)
    }

    data class Info(override val key: String, override val title: String, val sub: String) : SettingItem {
        override val searchText get() = sub
    }

    data class Action(override val key: String, override val title: String, val sub: String, val onClick: () -> Unit) : SettingItem {
        override val searchText get() = sub
    }

    data class Expandable(override val key: String, override val title: String, val sub: String, val lines: List<String>) : SettingItem {
        override val searchText get() = sub + " " + lines.joinToString(" ")
    }
}

/** What settings rows can ask the app to do. Implemented by the screen + ViewModel. */
interface SettingsActions {
    fun update(transform: (LauncherSettings) -> LauncherSettings)
    fun requestNotificationAccess()
    fun requestCalendarAccess()
    fun backup()
    fun restore()
    fun chooseBackground()
    fun clearBackground()
}

/** Open-source parts we ship, for settings › about › licences. */
val Licences = listOf(
    "outfit · sil open font licence 1.1",
    "inter · sil open font licence 1.1",
    "jetpack compose & androidx · apache 2.0",
    "kotlin & kotlinx · apache 2.0",
    "haze (blur) · apache 2.0",
)

/** The accent status line under each category on the settings list. */
fun SettingsCategory.summary(s: LauncherSettings, access: AccessState): String = when (this) {
    SettingsCategory.Home -> "${PinnedItem.entries.size} pins · status lines ${onOff(s.showStatusLines)}"
    SettingsCategory.Look -> listOfNotNull(s.themeMode.label, s.accent.label, "your photo".takeIf { s.backgroundImage != 0L })
        .joinToString(" · ")
    SettingsCategory.Privacy -> "offline · " + when {
        access.notifications && access.calendar -> "notifications + calendar"
        access.notifications -> "notifications only"
        access.calendar -> "calendar only"
        else -> "no permissions"
    }
    SettingsCategory.Music -> if (s.musicOnHome) "now playing on home" else "hidden from home"
    SettingsCategory.Accessibility -> buildList {
        add("${s.textSize.label} text")
        add("motion ${if (s.reduceMotion) "reduced" else "full"}")
        if (s.highContrast) add("high contrast")
        if (s.hand.oneHanded) add("${s.hand.label} hand")
    }.joinToString(" · ")
    SettingsCategory.About -> "version ${BuildConfig.VERSION_NAME} · licences"
}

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
): List<SettingItem> {
    val update = actions::update
    fun toggle(key: String, title: String, sub: String, on: Boolean, flip: (LauncherSettings) -> LauncherSettings) =
        SettingItem.Toggle(key, title, sub, on) { update(flip) }

    return when (category) {
        SettingsCategory.Home -> listOf(
            toggle("status_lines", "status lines", "one line of live data under each pin", s.showStatusLines) {
                it.copy(showStatusLines = !it.showStatusLines)
            },
            toggle("ghost_word", "ghost word", "faint day name behind the title", s.showGhostWord) {
                it.copy(showGhostWord = !it.showGhostWord)
            },
            toggle("glow", "background glow", "soft accent light behind the glass", s.showGlow) {
                it.copy(showGlow = !it.showGlow)
            },
        )
        SettingsCategory.Look -> listOfNotNull(
            SettingItem.Choice(
                key = "mode",
                title = "mode",
                options = ThemeMode.entries.map { mode ->
                    SettingItem.Choice.Option(mode.label, mode == s.themeMode) { update { it.copy(themeMode = mode) } }
                },
            ),
            SettingItem.Choice(
                key = "accent",
                title = "accent · applies instantly",
                swatches = true,
                options = AccentColor.entries.map { accent ->
                    SettingItem.Choice.Option(accent.label, accent == s.accent, accent) { update { it.copy(accent = accent) } }
                },
            ),
            SettingItem.Choice(
                key = "glass",
                title = "glass",
                options = GlassStrength.entries.map { strength ->
                    SettingItem.Choice.Option(strength.label, strength == s.glass) { update { it.copy(glass = strength) } }
                },
            ),
            SettingItem.Action(
                "background", "background image",
                backgroundStatus ?: if (s.backgroundImage != 0L) "your photo · tap to change" else "glows only · tap to pick a photo",
                actions::chooseBackground,
            ),
            if (s.backgroundImage != 0L) {
                SettingItem.Action("background_clear", "use glows only", "remove your photo", actions::clearBackground)
            } else {
                null
            },
            toggle(
                "album_art_background",
                "album art behind the glass",
                "while music plays, its cover replaces the background",
                s.albumArtBackground,
            ) {
                it.copy(albumArtBackground = !it.albumArtBackground)
            },
            toggle("glow_drift", "glow drift", "the background drifts slowly and follows the tilt of your phone", s.glowDrift) {
                it.copy(glowDrift = !it.glowDrift)
            },
        )
        SettingsCategory.Privacy -> listOf(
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
            SettingItem.Locked("offline", "works offline", "no internet permission, so nothing can leave the phone"),
            SettingItem.Locked("analytics", "no analytics", "due north collects nothing, ever"),
        )
        SettingsCategory.Music -> listOf(
            toggle("music_on_home", "now playing on home", "song and play state under music", s.musicOnHome) {
                it.copy(musicOnHome = !it.musicOnHome)
            },
        )
        SettingsCategory.Accessibility -> listOf(
            SettingItem.Choice(
                key = "hand",
                title = "one-handed · keeps every tap within thumb reach",
                options = Hand.entries.map { hand ->
                    SettingItem.Choice.Option(hand.label, hand == s.hand) { update { it.copy(hand = hand) } }
                },
            ),
            SettingItem.Choice(
                key = "text_size",
                title = "text size · try it, the list resizes",
                options = TextSize.entries.map { size ->
                    SettingItem.Choice.Option(size.label, size == s.textSize) { update { it.copy(textSize = size) } }
                },
            ),
            toggle("reduce_motion", "reduce motion", "cross-fades only: no drift, tilt or slides", s.reduceMotion) {
                it.copy(reduceMotion = !it.reduceMotion)
            },
            toggle("high_contrast", "high contrast", "solid surfaces, no glass, stronger text", s.highContrast) {
                it.copy(highContrast = !it.highContrast)
            },
        )
        SettingsCategory.About -> listOf(
            SettingItem.Info("version", "due north ${BuildConfig.VERSION_NAME}", "home and settings"),
            SettingItem.Info("bytes", "0 bytes sent", "ever. due north has no internet permission"),
            SettingItem.Action("backup", "backup layout", backupStatus ?: "save settings to a file you keep", actions::backup),
            SettingItem.Action("restore", "restore from backup", "load a saved file. applies instantly", actions::restore),
            SettingItem.Expandable("licences", "open source licences", "fonts and libraries used", Licences),
        )
    }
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
            val haystack = "${item.title} ${item.searchText} ${category.label}".lowercase()
            words.all { it in haystack }
        }.map { SettingSearchHit(category, it) }
    }
}
