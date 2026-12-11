package app.duenorth.launcher.data.settings

import app.duenorth.launcher.core.designsystem.AccentColor

/**
 * "Your colours": the custom colours you've made, so one you liked is a
 * single tap away next time, in look and in every mode.
 *
 *   ● ● ● ● ● ● ● ●  ◐ ◐ ◐  (+)
 *   the eight        yours  custom colour
 *
 * Kept as a short list of "#rrggbb" strings, newest first. Plain Kotlin,
 * so it's unit-tested on the JVM (see CustomColorsTest).
 */
object CustomColors {
    /** Enough to find a favourite again without the swatch row wrapping twice. */
    const val MAX = 4

    /** Puts [color] first (moving it if it's already there) and drops the oldest past [MAX]. */
    fun remember(list: List<String>, color: AccentColor): List<String> {
        if (!color.isCustom) return list
        return (listOf(color.key) + (list - color.key)).take(MAX)
    }

    /** Your colours as swatches. Anything unreadable is skipped. */
    fun swatches(list: List<String>): List<AccentColor> = list.mapNotNull { AccentColor.fromKey(it)?.takeIf(AccentColor::isCustom) }

    fun encode(list: List<String>): String = list.joinToString(",")

    fun decode(text: String?): List<String> =
        text.orEmpty().split(",").mapNotNull { AccentColor.parseHex(it)?.let(AccentColor::toHex) }.distinct().take(MAX)
}
