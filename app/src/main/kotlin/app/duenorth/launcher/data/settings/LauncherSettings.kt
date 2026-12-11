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
    // home
    val showStatusLines: Boolean = true,
    /**
     * settings › home › rows on home: the built-in rows you've switched off,
     * by name ("Camera", "Maps"…, see HomeRow). Saving the *hidden* ones means
     * a row added in a future version shows up on its own.
     * Phone, messages and settings can't be hidden.
     */
    val hiddenHomeRows: Set<String> = emptySet(),
    /**
     * settings › home › pinned apps: installed apps with their own row on
     * home, in order, above settings. Saved like messagingApps (see SavedList).
     */
    val pinnedApps: List<String> = emptyList(),
    /**
     * settings › home › messaging apps: the messengers the messages row
     * opens, in order. Empty = your default texting app. See MessagingApps and SavedList.
     */
    val messagingApps: List<String> = emptyList(),
    /**
     * settings › home › quick access: press and hold the arrow on home and
     * these apps bloom out around it (see ArrowMenu.kt). Saved like pinnedApps.
     * Empty = your default maps, calendar, browser and music apps.
     */
    val arrowShortcuts: List<String> = emptyList(),
    /** Holding the arrow opens the shortcuts. Off: holding does nothing, a tap still opens all apps. */
    val arrowShortcutsOn: Boolean = true,
    /**
     * Quick access in music only mode: the albums, artists, playlists and songs
     * that bloom out when you hold the arrow on the music hub (instead of apps).
     * Keys like "album:<id>" (see MusicShortcutRef). Empty = albums you played lately.
     */
    val musicShortcuts: List<String> = emptyList(),
    // music
    /**
     * settings › home screen › music only: the launcher opens straight to the
     * music hub and home is never shown. The hub takes home's place at the
     * bottom of the back stack (see Navigator), and a gear beside the arrow
     * keeps settings one tap away.
     */
    val musicOnly: Boolean = false,
    val musicOnHome: Boolean = true,
    /** Look up missing album covers online (MusicBrainz + Cover Art Archive). Only names are sent. */
    val onlineAlbumArt: Boolean = true,
    /** Look up synced lyrics online (LRCLIB). Only song, artist and album names are sent. */
    val onlineLyrics: Boolean = true,
    /** Plex offline mode: only downloaded Plex songs show and play; nothing streams or syncs. */
    val plexOffline: Boolean = false,
    // accessibility
    val textSize: TextSize = TextSize.Default,
    val reduceMotion: Boolean = false,
    val highContrast: Boolean = false,
    /** One-handed layout: which thumb the controls gather toward. */
    val hand: Hand = Hand.Both,
)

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
