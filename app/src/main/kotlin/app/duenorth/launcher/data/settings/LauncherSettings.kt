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
    /** Your own photo behind the glass: a version stamp, 0 = none (see BackgroundImageRepository). */
    val backgroundImage: Long = 0L,
    // home
    val showStatusLines: Boolean = true,
    val showGhostWord: Boolean = true,
    val showGlow: Boolean = true,
    // music
    val musicOnHome: Boolean = true,
    // accessibility
    val textSize: TextSize = TextSize.Default,
    val reduceMotion: Boolean = false,
    val highContrast: Boolean = false,
)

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
