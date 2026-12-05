package app.duenorth.launcher.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.duenorth.launcher.R

/*
 * Typography from the spec ("Type" section).
 *
 * Both fonts are bundled in res/font as *variable* fonts: one file holds every
 * weight. Passing a FontWeight makes Compose set the font's "wght" axis, so
 * Light and SemiBold below come from the same file. Bundling (rather than
 * downloadable Google Fonts) keeps the launcher fully offline.
 * Licences: /licenses (SIL Open Font License).
 */

/** Display face: titles, item names, ghost word. */
val Outfit = FontFamily(
    Font(R.font.outfit, FontWeight.Light),
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.SemiBold),
)

/** UI face: status lines and small labels. */
val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.SemiBold),
)

/** Named text styles. Screens pick a role (e.g. `itemName`), never a raw size. */
@Immutable
data class DueNorthTypography(
    /** "due north": 88 Light, tight tracking. */
    val title: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 88.sp,
        letterSpacing = (-0.045).em, lineHeight = 92.sp,
    ),
    /** "settings": same face, 72. */
    val titleSmall: TextStyle = title.copy(fontSize = 72.sp, lineHeight = 76.sp),
    /** Faint day word behind the title: 120 SemiBold. */
    val ghost: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 120.sp,
        letterSpacing = (-0.04).em, lineHeight = 120.sp,
    ),
    /** List row names: 27 Light. */
    val itemName: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 27.sp,
        letterSpacing = (-0.01).em, lineHeight = 32.sp,
    ),
    /** Accent status lines under names: Inter 13. */
    val status: TextStyle = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp,
    ),
    /** Small caps labels (e.g. A–Z letters): Inter 11 SemiBold, tracking 2. */
    val label: TextStyle = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp,
        letterSpacing = 2.sp, lineHeight = 16.sp,
    ),
    /** Word switches ("on", "off", "always") in settings. */
    val switchWord: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 20.sp, lineHeight = 26.sp,
    ),
)
