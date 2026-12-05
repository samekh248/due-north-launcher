package app.duenorth.launcher.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/*
 * Colour tokens from design/due-north-home-design-spec.md ("Colour" table).
 *
 * Rule from the spec: the accent only ever colours DATA (status lines, "on"
 * words). Names and icons stay neutral. Keep it that way when adding UI.
 */

/**
 * The accent colours the user can pick in settings › look.
 * [color] is used on dark backgrounds and for strokes; [onLight] is a darker
 * shade for small text on the light theme, so it passes WCAG AA contrast.
 */
enum class AccentColor(val label: String, val color: Color, val onLight: Color) {
    Orange("orange", Color(0xFFF0640A), Color(0xFFB04600)),
    Magenta("magenta", Color(0xFFE5197F), Color(0xFFA8105B)),
    Lime("lime", Color(0xFF8CBF26), Color(0xFF4A6D0F)),
    Cyan("cyan", Color(0xFF1BA1E2), Color(0xFF0B6898)),
    Violet("violet", Color(0xFF8B6DFF), Color(0xFF5737D6)),
}

/** Every colour the UI uses. Components read these, never raw hex values. */
@Immutable
data class DueNorthColors(
    val isDark: Boolean,
    val background: Color,
    val text: Color,
    val textSecondary: Color,
    /** Strokes, selection, glows. */
    val accent: Color,
    /** Accent for small text (status lines): contrast-safe on this background. */
    val accentText: Color,
    /** The frosted "well". In high contrast it's a solid surface instead. */
    val wellFill: Color,
    val wellLip: Color,
    val glowAccent: Color,
    val glowViolet: Color,
    /** The huge faint day word behind the title. */
    val ghost: Color,
    val bevelHighlight: Color,
    val bevelShadow: Color,
)

private val Violet = Color(0xFF7A5CFF)

/** Builds the palette for a mode + accent. Pure function: easy to preview and test. */
fun dueNorthColors(dark: Boolean, accent: AccentColor, highContrast: Boolean): DueNorthColors =
    if (dark) {
        val text = if (highContrast) Color.White else Color(0xFFF2F3F5)
        DueNorthColors(
            isDark = true,
            background = if (highContrast) Color.Black else Color(0xFF1D1F25),
            text = text,
            textSecondary = if (highContrast) Color(0xFFD5D8DF) else Color(0xFFAEB3BE),
            accent = accent.color,
            accentText = accent.color,
            wellFill = if (highContrast) Color(0xFF15161B) else Color(0xFF1D1F25).copy(alpha = 0.40f),
            wellLip = Color.White.copy(alpha = if (highContrast) 0.5f else 0.10f),
            glowAccent = if (highContrast) Color.Transparent else accent.color.copy(alpha = 0.32f),
            glowViolet = if (highContrast) Color.Transparent else Violet.copy(alpha = 0.26f),
            ghost = text.copy(alpha = 0.06f),
            bevelHighlight = Color.White.copy(alpha = 0.06f),
            bevelShadow = Color.Black.copy(alpha = 0.45f),
        )
    } else {
        val text = if (highContrast) Color.Black else Color(0xFF1F2330)
        DueNorthColors(
            isDark = false,
            background = if (highContrast) Color.White else Color(0xFFE4E6EC),
            text = text,
            textSecondary = if (highContrast) Color(0xFF2B2F3A) else Color(0xFF4F5563),
            accent = accent.color,
            accentText = accent.onLight,
            wellFill = if (highContrast) Color(0xFFF7F8FA) else Color(0xFFE4E6EC).copy(alpha = 0.42f),
            wellLip = if (highContrast) Color.Black.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.8f),
            glowAccent = if (highContrast) Color.Transparent else accent.color.copy(alpha = 0.28f),
            glowViolet = if (highContrast) Color.Transparent else Violet.copy(alpha = 0.22f),
            ghost = text.copy(alpha = 0.06f),
            bevelHighlight = Color.White.copy(alpha = 0.70f),
            bevelShadow = Color(0xFF9AA0AE).copy(alpha = 0.45f),
        )
    }
