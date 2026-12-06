package app.duenorth.launcher.data.settings

import app.duenorth.launcher.core.designsystem.AccentColor

/**
 * Everything the user can change, as one immutable value.
 *
 * Immutable + data class means: to change a setting you make a copy
 * (`settings.copy(highContrast = true)`), and Compose can cheaply tell
 * whether anything changed. This is the same idea as a Redux state object.
 */
data class LauncherSettings(
    // look
    val themeMode: ThemeMode = ThemeMode.Dark,
    val accent: AccentColor = AccentColor.Orange,
    val glowDrift: Boolean = true,
    val glass: GlassStrength = GlassStrength.Frosted,
    /** Your own photo behind the glass: a version stamp, 0 = none (see BackgroundImageRepository). */
    val backgroundImage: Long = 0L,
    /** While music plays, its album cover becomes the background behind the glass. */
    val albumArtBackground: Boolean = true,
    // home
    val showStatusLines: Boolean = true,
    val showGhostWord: Boolean = true,
    val showGlow: Boolean = true,
    /**
     * settings › home › messaging apps: the messengers the messages row
     * opens, in order. Empty = your default texting app. See MessagingApps.
     */
    val messagingApps: List<String> = emptyList(),
    // music
    val musicOnHome: Boolean = true,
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
}

enum class ThemeMode(val label: String) {
    Dark("dark"),
    Light("light"),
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
