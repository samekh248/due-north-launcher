package app.duenorth.launcher.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/*
 * Colour tokens from design/due-north-home-design-spec.md ("Colour" table)
 * and the Round 7 mockups (R7Dark / R7Light / R7Settings*).
 *
 * Rule from the spec: the accent only ever colours DATA (status lines, "on"
 * words). Names and icons stay neutral. Keep it that way when adding UI.
 * The one exception is opt-in: settings › look › icons lets you colour home's
 * icons ([IconColor]). That's its own token (homeIcon), never the accent.
 */

/**
 * An accent colour: one of the eight swatches from the R7 settings mockup,
 * or a colour you picked yourself with the custom colour picker.
 *
 *   ● ● ● ● ● ● ● ●  (+)      ← the eight presets, then "custom colour"
 *
 * [color] is the colour itself, used for strokes, glows and the swatch.
 * Small text needs more care: a 13sp status line must reach WCAG AA (4.5:1)
 * against the background, so [onDark] and [onLight] are the shades used for
 * text on each theme. For the presets they're hand-picked; for a custom
 * colour [custom] works them out (see [readableOn]).
 *
 * [key] is what gets saved: the preset's name ("Orange") or "#rrggbb" for a
 * custom colour. Presets keep the names the old enum used, so settings saved
 * by earlier versions still load.
 *
 * It's a data class rather than an enum because a custom colour can be any
 * of 16 million values. `AccentColor.Orange` and `AccentColor.presets` read
 * just like an enum did.
 */
@Immutable
data class AccentColor(
    val key: String,
    val label: String,
    val color: Color,
    val onLight: Color,
    val onDark: Color = color,
) {
    /** A colour you picked with the custom colour picker (not one of the eight). */
    val isCustom: Boolean get() = key.startsWith("#")

    /** The shade to use for small text on the current background. */
    fun forText(dark: Boolean): Color = if (dark) onDark else onLight

    companion object {
        val Orange = AccentColor("Orange", "orange", Color(0xFFF0640A), Color(0xFFB04600))
        val Magenta = AccentColor("Magenta", "magenta", Color(0xFFE3197B), Color(0xFFA8105B))
        val Cyan = AccentColor("Cyan", "cyan", Color(0xFF1BA1E2), Color(0xFF0B6A99))
        val Lime = AccentColor("Lime", "lime", Color(0xFF8CBF26), Color(0xFF4E7012))
        val Red = AccentColor("Red", "red", Color(0xFFE51400), Color(0xFFA80F00))
        val Teal = AccentColor("Teal", "teal", Color(0xFF00ABA9), Color(0xFF00706E))
        val Purple = AccentColor("Purple", "purple", Color(0xFFA24BD8), Color(0xFF7A2FB0))
        val Amber = AccentColor("Amber", "amber", Color(0xFFF0A30A), Color(0xFF8A5C00))

        /** The swatches, in the order settings shows them. */
        val presets: List<AccentColor> = listOf(Orange, Magenta, Cyan, Lime, Red, Teal, Purple, Amber)

        /**
         * A colour you picked. Alpha is dropped (an accent is always solid), and
         * the text shades are nudged until they're readable on each theme.
         */
        fun custom(color: Color): AccentColor {
            // Round to what "#rrggbb" can hold, so the colour you pick equals the one read back after a restart.
            val hex = toHex(color)
            val solid = parseHex(hex) ?: color.copy(alpha = 1f)
            return AccentColor(
                key = hex,
                label = hex,
                color = solid,
                onLight = readableOn(solid, LightBackground),
                onDark = readableOn(solid, DarkBackground),
            )
        }

        /** "Orange" → the preset; "#3a7bff" → a custom colour; anything else → null. */
        fun fromKey(key: String?): AccentColor? {
            if (key == null) return null
            presets.firstOrNull { it.key == key }?.let { return it }
            return parseHex(key)?.let(::custom)
        }

        /** "#3a7bff" (or "3A7BFF") → the colour; null if it isn't six hex digits. */
        fun parseHex(text: String): Color? {
            val digits = text.trim().removePrefix("#")
            if (digits.length != 6 || digits.any { it.lowercaseChar() !in "0123456789abcdef" }) return null
            return Color(0xFF000000 or digits.toLong(16))
        }

        /** The colour as "#rrggbb", lowercase like everything else we show. */
        fun toHex(color: Color): String {
            val argb = color.toArgb()
            return "#" + (argb and 0xFFFFFF).toString(16).padStart(6, '0')
        }
    }
}

/** The two backgrounds from the spec's colour table. Text contrast is measured against these. */
internal val DarkBackground = Color(0xFF1D1F25)
internal val LightBackground = Color(0xFFE4E6EC)

/** WCAG AA for small text. */
private const val MIN_TEXT_CONTRAST = 4.5f

/**
 * [color], made just dark enough (on a light background) or light enough
 * (on a dark one) to reach 4.5:1 contrast for small text. A colour that
 * already passes comes back unchanged, so the hue you picked is kept as far
 * as possible.
 *
 *   picked #3a7bff on light #E4E6EC → 3.2:1 ✗ → step towards black → #2a59b8 4.6:1 ✓
 */
internal fun readableOn(color: Color, background: Color): Color {
    val towards = if (background.luminance() > 0.5f) Color.Black else Color.White
    var t = 0f
    var shade = color
    while (contrast(shade, background) < MIN_TEXT_CONTRAST && t < 1f) {
        t += 0.04f
        shade = lerp(color, towards, t.coerceAtMost(1f))
    }
    return shade
}

/** The WCAG contrast ratio between two colours (1 = same, 21 = black on white). */
internal fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/**
 * settings › look › icons: the colour of the icons on home (the line icons
 * beside each row, pinned apps, and the glyphs in quick access).
 *
 * The spec keeps icons neutral, so [Neutral] (the text colour) is the
 * default. Otherwise it's an [AccentColor]: one of the eight swatches or a
 * custom colour, using the same readable shade on the light theme.
 *
 * Saved by [key]: "Neutral", a preset's name, or "#rrggbb".
 */
@Immutable
data class IconColor(val shade: AccentColor?) {
    val key: String get() = shade?.key ?: NEUTRAL_KEY
    val label: String get() = shade?.label ?: "neutral"

    /** The colour to draw icons in, given the theme and its neutral text colour. */
    fun resolve(dark: Boolean, neutral: Color): Color = shade?.forText(dark) ?: neutral

    companion object {
        private const val NEUTRAL_KEY = "Neutral"
        val Neutral = IconColor(null)

        /** Neutral, then the eight accent swatches. */
        val presets: List<IconColor> = listOf(Neutral) + AccentColor.presets.map(::IconColor)

        fun fromKey(key: String?): IconColor? = when (key) {
            null -> null
            NEUTRAL_KEY -> Neutral
            else -> AccentColor.fromKey(key)?.let(::IconColor)
        }
    }
}

/** Every colour the UI uses. Components read these, never raw hex values. */
@Immutable
data class DueNorthColors(
    val isDark: Boolean,
    /** High contrast: solid surfaces instead of glass (spec "Settings"). */
    val solidSurfaces: Boolean,
    val background: Color,
    val text: Color,
    val textSecondary: Color,
    /** Strokes, selection, glows. */
    val accent: Color,
    /** Accent for small text (status lines): contrast-safe on this background. */
    val accentText: Color,
    /** The frosted "well" tint drawn over the blur. In high contrast it's opaque. */
    val wellFill: Color,
    /** Used instead of [wellFill] when the device can't blur: a bit more opaque, so text stays legible. */
    val wellFallback: Color,
    /**
     * Acrylic's luminosity layer: the brightness (0 black – 1 white) the glass
     * pulls its backdrop towards. Dark glass settles dim, light glass bright.
     */
    val glassLuminance: Float,
    /**
     * A whisper of the accent mixed into the glass (Acrylic's colour tint), so
     * the material feels like yours. Too faint to colour any text or icon, so
     * the "accent is for data" rule still holds for everything you read.
     */
    val glassTint: Color,
    /** Light catching the well's sloped bottom edge (spec: inset 0 -10 16 -12). */
    val wellHighlight: Color,
    /** The 1px lip under the well. */
    val wellLip: Color,
    val glowAccent: Color,
    val glowViolet: Color,
    /** Icons on home and in quick access (settings › look › icons). Neutral unless you pick a colour. */
    val homeIcon: Color,
    /** The huge faint day word behind the title. */
    val ghost: Color,
    /** Your scrolling text above the day word: the ghost's colour, a little more opaque. */
    val marquee: Color,
    /** The thin line between settings sections. */
    val hairline: Color,
    /** Edge of the custom colour picker's card and of swatches that would vanish into the background. */
    val swatchEdge: Color,
    /**
     * Text fields: a small pane of frosted glass on top of the well. [fieldFill] is
     * its milky tint (lighter than the well, so it reads as a separate pane), and
     * the edge brightens from [fieldEdge] to [fieldEdgeFocused] while you type.
     */
    val fieldFill: Color,
    val fieldEdge: Color,
    val fieldEdgeFocused: Color,
    /** Raised-screen bevel: light on the top-left edges, shadow on the bottom-right. */
    val bevelHighlight: Color,
    val bevelShadow: Color,
)

private val Violet = Color(0xFF7A5CFF)

/**
 * Builds the palette for a mode + accent. Pure function: easy to preview and test.
 *
 * @param glow settings › home › background glow. Off hides both glows.
 * @param glassAlpha settings › look › glass: tint opacity over the blur.
 * @param glassFallbackAlpha tint opacity where blur isn't available.
 * @param iconColor settings › look › icons: the colour of home's icons.
 */
fun dueNorthColors(
    dark: Boolean,
    accent: AccentColor,
    highContrast: Boolean,
    glow: Boolean = true,
    glassAlpha: Float = 0.62f,
    glassFallbackAlpha: Float = 0.82f,
    iconColor: IconColor = IconColor.Neutral,
): DueNorthColors {
    val showGlow = glow && !highContrast
    return if (dark) {
        val text = if (highContrast) Color.White else Color(0xFFF2F3F5)
        val bg = if (highContrast) Color.Black else DarkBackground
        DueNorthColors(
            isDark = true,
            solidSurfaces = highContrast,
            background = bg,
            text = text,
            textSecondary = if (highContrast) Color(0xFFD5D8DF) else Color(0xFFAEB3BE),
            accent = accent.color,
            accentText = accent.onDark,
            wellFill = if (highContrast) Color(0xFF15161B) else Color(0xFF1D1F25).copy(alpha = glassAlpha),
            wellFallback = if (highContrast) Color(0xFF15161B) else Color(0xFF1D1F25).copy(alpha = glassFallbackAlpha),
            glassLuminance = 0.13f,
            glassTint = if (highContrast) Color.Transparent else accent.color.copy(alpha = 0.05f),
            wellHighlight = if (highContrast) Color.Transparent else Color(0xFF3E414B).copy(alpha = 0.35f),
            wellLip = if (highContrast) Color.White.copy(alpha = 0.5f) else Color(0xFF3E414B).copy(alpha = 0.30f),
            glowAccent = if (showGlow) accent.color.copy(alpha = 0.32f) else Color.Transparent,
            glowViolet = if (showGlow) Violet.copy(alpha = 0.26f) else Color.Transparent,
            homeIcon = iconColor.resolve(dark = true, neutral = text),
            ghost = text.copy(alpha = 0.06f),
            marquee = text.copy(alpha = 0.11f),
            hairline = text.copy(alpha = if (highContrast) 0.35f else 0.08f),
            swatchEdge = text.copy(alpha = if (highContrast) 0.6f else 0.18f),
            fieldFill = if (highContrast) Color(0xFF15161B) else Color.White.copy(alpha = 0.07f),
            fieldEdge = text.copy(alpha = if (highContrast) 0.6f else 0.14f),
            fieldEdgeFocused = text.copy(alpha = if (highContrast) 1f else 0.32f),
            bevelHighlight = Color(0xFF40434D).copy(alpha = 0.55f),
            bevelShadow = Color.Black.copy(alpha = 0.65f),
        )
    } else {
        val text = if (highContrast) Color.Black else Color(0xFF1F2330)
        val bg = if (highContrast) Color.White else LightBackground
        DueNorthColors(
            isDark = false,
            solidSurfaces = highContrast,
            background = bg,
            text = text,
            textSecondary = if (highContrast) Color(0xFF2B2F3A) else Color(0xFF4F5563),
            accent = accent.color,
            accentText = accent.onLight,
            wellFill = if (highContrast) Color(0xFFF7F8FA) else Color(0xFFE4E6EC).copy(alpha = glassAlpha),
            wellFallback = if (highContrast) Color(0xFFF7F8FA) else Color(0xFFE4E6EC).copy(alpha = glassFallbackAlpha),
            glassLuminance = 0.86f,
            glassTint = if (highContrast) Color.Transparent else accent.color.copy(alpha = 0.04f),
            wellHighlight = if (highContrast) Color.Transparent else Color.White.copy(alpha = 0.80f),
            wellLip = if (highContrast) Color.Black.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.60f),
            glowAccent = if (showGlow) accent.color.copy(alpha = 0.28f) else Color.Transparent,
            glowViolet = if (showGlow) Violet.copy(alpha = 0.22f) else Color.Transparent,
            homeIcon = iconColor.resolve(dark = false, neutral = text),
            ghost = text.copy(alpha = 0.06f),
            marquee = text.copy(alpha = 0.11f),
            hairline = text.copy(alpha = if (highContrast) 0.35f else 0.10f),
            swatchEdge = text.copy(alpha = if (highContrast) 0.6f else 0.20f),
            fieldFill = if (highContrast) Color.White else Color.White.copy(alpha = 0.45f),
            fieldEdge = text.copy(alpha = if (highContrast) 0.6f else 0.12f),
            fieldEdgeFocused = text.copy(alpha = if (highContrast) 1f else 0.30f),
            bevelHighlight = Color.White.copy(alpha = 0.95f),
            bevelShadow = Color(0xFFA3A8B6).copy(alpha = 0.50f),
        )
    }
}
