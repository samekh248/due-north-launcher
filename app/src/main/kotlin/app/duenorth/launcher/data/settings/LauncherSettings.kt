package app.duenorth.launcher.data.settings

import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.IconColor

/**
 * Everything the user can change, as one immutable value.
 *
 * Immutable + data class means: to change a setting you make a copy
 * (`settings.copy(highContrast = true)`), and Compose can cheaply tell
 * whether anything changed. This is the same idea as a Redux state object.
 */
data class LauncherSettings(
    // look
    val themeMode: ThemeMode = ThemeMode.System,
    val accent: AccentColor = AccentColor.Orange,
    /** settings › look › icons: home's row icons and quick access glyphs. Neutral = the spec's look. */
    val iconColor: IconColor = IconColor.Neutral,
    /**
     * Your colours: the last few you made with the custom colour picker, newest
     * first, as "#rrggbb" (see CustomColors). Shown as extra swatches.
     */
    val customColors: List<String> = emptyList(),
    val glowDrift: Boolean = true,
    val glass: GlassStrength = GlassStrength.Frosted,
    /** Your own photo behind the glass: a version stamp, 0 = none (see BackgroundImageRepository). */
    val backgroundImage: Long = 0L,
    /** While music plays, its album cover becomes the background behind the glass. */
    val albumArtBackground: Boolean = true,
    /** The faint day name behind the title (settings › look). */
    val showGhostWord: Boolean = true,
    /**
     * Your own words, drifting slowly across the top of home just above the
     * day name (settings › look › scrolling text). Empty = none.
     */
    val marqueeText: String = "",
    /** Soft accent light behind the glass (settings › look). */
    val showGlow: Boolean = true,
    /** Home's words arrive in an alien script, then turn into letters (settings › look, see Decode.kt). */
    val matrixText: Boolean = false,
    // home
    val showStatusLines: Boolean = true,
    /**
     * settings › modes: every mode, in picker order (see LauncherMode).
     * Rows on home, pinned apps and quick access live inside each mode.
     */
    val modes: List<LauncherMode> = Modes.builtIns,
    /** The mode you're in now. Only changes when you pick another. */
    val activeModeId: String = Modes.EVERYDAY,
    /** The mode Due North starts in after the phone restarts. */
    val defaultModeId: String = Modes.EVERYDAY,
    /**
     * settings › home › messaging apps: the messengers the messages row
     * opens, in order. Empty = your default texting app. Shared by every mode.
     * See MessagingApps and SavedList.
     */
    val messagingApps: List<String> = emptyList(),
    /**
     * Apps you've hidden from all apps (press and hold › hide from all apps),
     * by settings key, like pinned apps. Shared by every mode: hiding is about
     * the phone, not what you're doing. A hidden app still opens from home or
     * quick access if it's pinned there. See settings › home › hidden apps.
     */
    val hiddenApps: List<String> = emptyList(),
    // music
    val musicOnHome: Boolean = true,
    /** Look up missing album covers online (MusicBrainz + Cover Art Archive). Only names are sent. */
    val onlineAlbumArt: Boolean = true,
    /** Look up synced lyrics online (LRCLIB). Only song, artist and album names are sent. */
    val onlineLyrics: Boolean = true,
    /** Plex offline mode: only downloaded Plex songs show and play; nothing streams or syncs. */
    val plexOffline: Boolean = false,
    /**
     * Most space Plex downloads may use, in gigabytes. 0 = no limit (downloads
     * still always leave 2 GB free on the phone).
     */
    val downloadLimitGb: Int = 0,
    // accessibility
    val textSize: TextSize = TextSize.Default,
    val reduceMotion: Boolean = false,
    val highContrast: Boolean = false,
    /** One-handed layout: which thumb the controls gather toward. */
    val hand: Hand = Hand.Both,
) {
    // ── The mode you're in ──────────────────────────────────────────────
    // Read-only shortcuts into the active mode, so most screens can keep
    // asking `settings.pinnedApps` without knowing modes exist. To change one,
    // use editMode: `settings.editMode { it.copy(pinnedApps = …) }`.

    /** The mode you're in. */
    val mode: LauncherMode get() = Modes.find(modes, activeModeId)

    /** settings › home › rows on home: built-in rows switched off in this mode, by name (see HomeRow). */
    val hiddenHomeRows: Set<String> get() = mode.hiddenHomeRows

    /** settings › home › pinned apps: installed apps with their own row on home, in order. */
    val pinnedApps: List<String> get() = mode.pinnedApps

    /** settings › home › quick access: the apps that bloom out when you hold the arrow. */
    val arrowShortcuts: List<String> get() = mode.quickAccess

    /** Holding the arrow opens quick access. Off: holding does nothing, a tap still opens all apps. */
    val arrowShortcutsOn: Boolean get() = mode.quickAccessOn

    /** Quick access in a music mode: albums, artists, playlists, songs ("album:<id>"…, see MusicShortcutRef). */
    val musicShortcuts: List<String> get() = mode.musicShortcuts

    /** This mode opens to the music hub instead of home (what "music only" used to be). */
    val musicOnly: Boolean get() = mode.opensTo == ModeRoot.Music

    /** The accent on screen: this mode's own, or the one from settings › look. */
    val activeAccent: AccentColor get() = mode.accent ?: accent

    /** The scrolling text on home: this mode's own, or the one from settings › look. */
    val activeMarqueeText: String get() = mode.marqueeText ?: marqueeText

    /** Changes one mode (the one you're in, unless you name another). */
    fun editMode(id: String = activeModeId, transform: (LauncherMode) -> LauncherMode): LauncherSettings =
        copy(modes = Modes.edit(modes, id, transform))

    /** The mode with [id], or the one you're in when [id] is null or gone. */
    fun modeOrActive(id: String?): LauncherMode = modes.firstOrNull { it.id == id } ?: mode
}

/**
 * How see-through the glass well is: the opacity of its tint over the blur.
 * The spec's 40% is "light"; "frosted" is the default after trying it on a
 * real phone with a photo behind.
 */
enum class GlassStrength(val label: String, val tintAlpha: Float, val fallbackAlpha: Float) {
    Light("light", 0.40f, 0.72f),
    Frosted("frosted", 0.62f, 0.82f),
    Dense("dense", 0.80f, 0.90f),
}

/**
 * settings › accessibility › one-handed.
 *
 *   Both  — the standard layout: rows from the top, arrow top right.
 *   Right — rows hug the right edge and sit low; arrow and search at the bottom right.
 *   Left  — the same, mirrored for the left thumb.
 */
enum class Hand(val label: String) {
    Both("off"),
    Right("right"),
    Left("left"),
    ;

    /** True when rows, the arrow and search fields gather at the bottom. */
    val oneHanded: Boolean get() = this != Both

    /**
     * The other thumb, for double-tapping beside the arrow on home:
     * right ↔ left. Off has no other side, so it stays off.
     */
    val otherHand: Hand
        get() = when (this) {
            Right -> Left
            Left -> Right
            Both -> Both
        }
}

/**
 * settings › look › mode.
 *
 *   System — follow Android's own dark theme setting (Settings › Display),
 *            switching live when it changes, e.g. on a sunset schedule.
 *   Dark   — always dark.
 *   Light  — always light.
 *
 * System is the default so a new install matches the rest of the phone.
 */
enum class ThemeMode(val label: String) {
    System("system"),
    Dark("dark"),
    Light("light"),
    ;

    /** Whether to draw the dark theme, given whether Android is in dark mode right now. */
    fun isDark(systemIsDark: Boolean): Boolean = when (this) {
        System -> systemIsDark
        Dark -> true
        Light -> false
    }
}

/** Multiplier applied to list text (spec: "text size rescales the list"). */
enum class TextSize(val label: String, val scale: Float) {
    Small("small", 0.88f),
    Default("default", 1f),
    Large("large", 1.2f),
}

/** Returns the next value, wrapping around. Used by tap-to-cycle word switches. */
inline fun <reified E : Enum<E>> E.next(): E {
    val all = enumValues<E>()
    return all[(ordinal + 1) % all.size]
}
