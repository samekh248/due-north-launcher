package app.duenorth.launcher.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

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
 * The accent colours the user can pick in settings › look (the eight
 * swatches from the R7 settings mockup).
 *
 * [color] is used on dark backgrounds and for strokes; [onLight] is a darker
 * shade for small text on the light theme, so 13sp status lines pass WCAG AA
 * (4.5:1) against the light background #E4E6EC.
 */
enum class AccentColor(val label: String, val color: Color, val onLight: Color) {
    Orange("orange", Color(0xFFF0640A), Color(0xFFB04600)),
    Magenta("magenta", Color(0xFFE3197B), Color(0xFFA8105B)),
    Cyan("cyan", Color(0xFF1BA1E2), Color(0xFF0B6A99)),
    Lime("lime", Color(0xFF8CBF26), Color(0xFF4E7012)),
    Red("red", Color(0xFFE51400), Color(0xFFA80F00)),
    Teal("teal", Color(0xFF00ABA9), Color(0xFF00706E)),
    Purple("purple", Color(0xFFA24BD8), Color(0xFF7A2FB0)),
    Amber("amber", Color(0xFFF0A30A), Color(0xFF8A5C00)),
    ;

    /** The shade to use for small text on the current background. */
    fun forText(dark: Boolean): Color = if (dark) color else onLight
}

/**
 * settings › look › icons: the colour of the icons on home (the line icons
 * beside each row, pinned apps, and the glyphs in quick access).
 *
 * The spec keeps icons neutral, so [Neutral] (the text colour) is the
 * default. The other choices reuse the eight accent shades, so an icon
 * colour always looks like it belongs with the accent swatches, and on the
 * light theme uses the darker shade that stays readable on the pale background.
 *
 * Stored by name, so reordering this list never changes anyone's choice.
 */
enum class IconColor(val label: String, val shade: AccentColor?) {
    Neutral("neutral", null),
    Orange("orange", AccentColor.Orange),
    Magenta("magenta", AccentColor.Magenta),
    Cyan("cyan", AccentColor.Cyan),
    Lime("lime", AccentColor.Lime),
    Red("red", AccentColor.Red),
    Teal("teal", AccentColor.Teal),
    Purple("purple", AccentColor.Purple),
    Amber("amber", AccentColor.Amber),
    ;

    /** The colour to draw icons in, given the theme and its neutral text colour. */
    fun resolve(dark: Boolean, neutral: Color): Color = shade?.forText(dark) ?: neutral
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
        val bg = if (highContrast) Color.Black else Color(0xFF1D1F25)
        DueNorthColors(
            isDark = true,
            solidSurfaces = highContrast,
            background = bg,
            text = text,
            textSecondary = if (highContrast) Color(0xFFD5D8DF) else Color(0xFFAEB3BE),
            accent = accent.color,
            accentText = accent.color,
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
            bevelHighlight = Color(0xFF40434D).copy(alpha = 0.55f),
            bevelShadow = Color.Black.copy(alpha = 0.65f),
        )
    } else {
        val text = if (highContrast) Color.Black else Color(0xFF1F2330)
        val bg = if (highContrast) Color.White else Color(0xFFE4E6EC)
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
            bevelHighlight = Color.White.copy(alpha = 0.95f),
            bevelShadow = Color(0xFFA3A8B6).copy(alpha = 0.50f),
        )
    }
}
