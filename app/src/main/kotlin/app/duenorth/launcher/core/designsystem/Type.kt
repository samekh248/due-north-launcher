package app.duenorth.launcher.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.duenorth.launcher.R

/*
 * Typography from the spec ("Type" section).
 *
 * Both fonts are bundled in res/font as one file per weight
 * (outfit_w300 … outfit_w900, inter_w400 … inter_w900). They were cut from
 * the official variable fonts with fontTools (Inter limited to Latin
 * scripts to keep the app small; other scripts fall back to the system font).
 *
 * Why not one variable file? Compose is meant to set the variable font's
 * "wght" axis from FontWeight, but on device the weight never changed:
 * every weight drew the file's default (Outfit's is Thin), so asking for
 * bolder text did nothing. Separate static files make the weight a plain
 * file choice, which can't silently fail.
 *
 * Bundling (rather than downloadable Google Fonts) keeps the launcher fully
 * offline. Licences: /licenses (SIL Open Font License).
 * The timer also bundles Kanit (see KanitTimer below).
 */

/** Display face: titles, item names, ghost word. */
val Outfit = FontFamily(
    Font(R.font.outfit_w300, FontWeight.Light),
    Font(R.font.outfit_w400, FontWeight.Normal),
    Font(R.font.outfit_w500, FontWeight.Medium),
    Font(R.font.outfit_w600, FontWeight.SemiBold),
    Font(R.font.outfit_w700, FontWeight.Bold),
    Font(R.font.outfit_w800, FontWeight.ExtraBold),
    Font(R.font.outfit_w900, FontWeight.Black),
)

/** UI face: status lines and small labels. */
val Inter = FontFamily(
    Font(R.font.inter_w400, FontWeight.Normal),
    Font(R.font.inter_w500, FontWeight.Medium),
    Font(R.font.inter_w600, FontWeight.SemiBold),
    Font(R.font.inter_w700, FontWeight.Bold),
    Font(R.font.inter_w800, FontWeight.ExtraBold),
    Font(R.font.inter_w900, FontWeight.Black),
)

/**
 * The sporty face: Kanit italic, leaning forward like it's running. Used by the
 * workout timer, and by home's rows in workout mode ([sporty]).
 * Our copy is cut down to Latin and has tabular digits added (every digit the same
 * width, so a countdown doesn't wobble): see tools/make_timer_font.py.
 */
val KanitTimer = FontFamily(
    Font(R.font.kanit_timer_w300_italic, FontWeight.Light, FontStyle.Italic),
    Font(R.font.kanit_timer_w400_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.kanit_timer_w500_italic, FontWeight.Medium, FontStyle.Italic),
    Font(R.font.kanit_timer_w600_italic, FontWeight.SemiBold, FontStyle.Italic),
    Font(R.font.kanit_timer_w700_italic, FontWeight.Bold, FontStyle.Italic),
    Font(R.font.kanit_timer_w800_italic, FontWeight.ExtraBold, FontStyle.Italic),
    Font(R.font.kanit_timer_w900_italic, FontWeight.Black, FontStyle.Italic),
)

/** Named text styles. Screens pick a role (e.g. `itemName`), never a raw size. */
@Immutable
data class DueNorthTypography(
    /** "due north": 88 Light, tracking −3 (mockup). */
    val title: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 88.sp,
        letterSpacing = (-3).sp, lineHeight = 88.sp,
    ),
    /** "settings": same face, 72, tracking −2.5. */
    val titleSmall: TextStyle = title.copy(fontSize = 72.sp, lineHeight = 72.sp, letterSpacing = (-2.5).sp),
    /** Faint day word behind the title: 120 SemiBold, tracking −5. */
    val ghost: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 120.sp,
        letterSpacing = (-5).sp, lineHeight = 120.sp,
    ),
    /** Your scrolling text above the ghost word: exactly the ghost word's style (120 SemiBold, −5). */
    val marquee: TextStyle = ghost,
    /** Section under the title ("apps", "look"): 30 Light, secondary colour. */
    val section: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 30.sp, lineHeight = 34.sp,
    ),
    /** List row names on home and the settings list: 27 Light. */
    val itemName: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 27.sp,
        letterSpacing = (-0.01).em, lineHeight = 31.sp,
    ),
    /** Mode names in the mode picker: 40 Light, big enough to hit with a glance. */
    val modeName: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 40.sp,
        letterSpacing = (-0.01).em, lineHeight = 46.sp,
    ),
    /** Denser rows (all apps) and setting titles: 22 Light. */
    val itemNameSmall: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 22.sp, lineHeight = 26.sp,
    ),
    /** Accent status lines under names, and setting descriptions: Inter 13. */
    val status: TextStyle = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp,
    ),
    /** Small caps labels (A–Z letters, "MODE"): Inter 11 SemiBold, tracking 2. */
    val label: TextStyle = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp,
        letterSpacing = 2.sp, lineHeight = 16.sp,
    ),
    /** Word switches ("on", "off", "always") in settings: 20 Regular. */
    val switchWord: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 20.sp, lineHeight = 26.sp,
    ),
    /** Pick-one words ("dark  light", "small  default  large"): 28 Light. */
    val choiceWord: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 28.sp, lineHeight = 34.sp,
    ),
    /** Song title on now playing: 30 Light. */
    val nowPlayingTitle: TextStyle = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight.Light, fontSize = 30.sp, lineHeight = 33.sp,
    ),
    /*
     * The workout timer (feature/timer) is sporty throughout, so it reads from
     * across the gym: Kanit ExtraBold Italic digits and words, Kanit Bold Italic
     * small text. Kanit has no tnum feature, so our copy of the font has tabular
     * digits built in: "1:11" and "0:58" are the same width.
     */
    /**
     * The full-screen countdown. 136 is only the starting point: the clock
     * grows it to fill the screen (FitDigits). Spacing and line height are
     * in em, so they grow with it.
     */
    val timerDigits: TextStyle = TextStyle(
        fontFamily = KanitTimer, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, fontSize = 136.sp, lineHeight = 1.1.em,
        letterSpacing = (-0.01).em, fontFeatureSettings = "tnum", textAlign = TextAlign.Center, textDirection = TextDirection.Ltr,
    ),
    /** The 3-2-1 before it starts, grown to fit like the countdown. */
    val timerLeadIn: TextStyle = TextStyle(
        fontFamily = KanitTimer, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, fontSize = 240.sp, lineHeight = 1.1.em,
        letterSpacing = (-0.01).em, fontFeatureSettings = "tnum", textAlign = TextAlign.Center, textDirection = TextDirection.Ltr,
    ),
    /** Setup's main number (canvas board 20): drawn lime, drag it up or down. Shrinks to fit. */
    val timerSetupBig: TextStyle = TextStyle(
        fontFamily = KanitTimer, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, fontSize = 112.sp, lineHeight = 1.05.em,
        letterSpacing = (-0.01).em, fontFeatureSettings = "tnum", textAlign = TextAlign.Center, textDirection = TextDirection.Ltr,
    ),
    /** Setup's other numbers (rounds, rest): smaller, white. */
    val timerSetupSecond: TextStyle = TextStyle(
        fontFamily = KanitTimer, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, fontSize = 76.sp, lineHeight = 1.05.em,
        letterSpacing = (-0.01).em, fontFeatureSettings = "tnum", textAlign = TextAlign.Center, textDirection = TextDirection.Ltr,
    ),
    /** The widget on home and the setup numbers: 56. */
    val timerNumber: TextStyle = TextStyle(
        fontFamily = KanitTimer, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, fontSize = 56.sp, lineHeight = 62.sp,
        letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr,
    ),
    /** The timer's small words: choices, recent setups, hints. 15. */
    val timerSmall: TextStyle = TextStyle(
        fontFamily = KanitTimer, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, fontSize = 15.sp, lineHeight = 22.sp,
        textDirection = TextDirection.Ltr,
    ),
    /** "work", "rest", "6 rounds", "+1 round", "start": 28. */
    val timerWord: TextStyle = TextStyle(
        fontFamily = KanitTimer, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, fontSize = 28.sp, lineHeight = 34.sp,
        letterSpacing = (-0.3).sp, textDirection = TextDirection.Ltr,
    ),
)

/**
 * The typography for the current settings.
 *
 * - Weights: the dark theme uses the design's own weights
 *   ([BASE_WEIGHT_STEPS] = 0). The [lightTheme] goes one step heavier
 *   (Light → Normal, Normal → Medium): dark text on a bright, busy glass
 *   washes out soonest.
 * - Text direction: always left to right, even when the layout is mirrored.
 * - [alignRight]: one-handed, right hand. Multi-line text (setting
 *   descriptions, long song titles) lines up on the right edge too.
 *   (Rows and columns are mirrored separately, in DueNorthShell.)
 */
fun dueNorthTypography(lightTheme: Boolean, alignRight: Boolean): DueNorthTypography {
    val base = DueNorthTypography()
    val steps = BASE_WEIGHT_STEPS + if (lightTheme) LIGHT_THEME_EXTRA_STEPS else 0
    fun TextStyle.adjust(): TextStyle = copy(
        fontWeight = fontWeight?.heavier(steps),
        textAlign = if (alignRight) TextAlign.Right else textAlign,
        // Always read left to right. Right-handed mode mirrors the layout by switching
        // to right-to-left, and text with no direction of its own follows the layout:
        // "12 songs · 0 min" would come out as "songs · 0 min 12", and "add to
        // playlist…" as "…add to playlist". (Alignment is absolute, above, so the
        // right-hand edge still lines up.)
        textDirection = TextDirection.Ltr,
    )
    return DueNorthTypography(
        title = base.title.adjust(),
        titleSmall = base.titleSmall.adjust(),
        ghost = base.ghost.adjust(),
        // Never right-aligned: it scrolls past, so it has no resting edge.
        marquee = base.marquee.adjust().copy(textAlign = base.marquee.textAlign),
        section = base.section.adjust(),
        itemName = base.itemName.adjust(),
        itemNameSmall = base.itemNameSmall.adjust(),
        status = base.status.adjust(),
        label = base.label.adjust(),
        switchWord = base.switchWord.adjust(),
        choiceWord = base.choiceWord.adjust(),
        nowPlayingTitle = base.nowPlayingTitle.adjust(),
        // The timer's styles stay as drawn: already bold, and centred or left-aligned on purpose.
    )
}

/** 100-unit weight steps added to every style, in both themes. 0 = the design's weights. */
private const val BASE_WEIGHT_STEPS = 0

/** Extra steps for the light theme. */
private const val LIGHT_THEME_EXTRA_STEPS = 1

/**
 * [steps] × 100 heavier, capped at 900 (Black). Every step from 400 to 900
 * has its own bundled file.
 */
private fun FontWeight.heavier(steps: Int): FontWeight =
    FontWeight((weight + steps * 100).coerceAtMost(900))

/**
 * The same typography in the sporty face (workout mode's home, see SportyType in
 * Theme.kt). Every style keeps its size and spacing; the family becomes Kanit
 * italic and the weight goes [SPORTY_WEIGHT_STEPS] heavier, so thin names
 * (Light) become Medium: sporty, but still lighter than the timer's digits.
 */
fun DueNorthTypography.sporty(): DueNorthTypography {
    fun TextStyle.kanit(): TextStyle = copy(
        fontFamily = KanitTimer,
        fontStyle = FontStyle.Italic,
        fontWeight = (fontWeight ?: FontWeight.Normal).heavier(SPORTY_WEIGHT_STEPS),
    )
    return copy(
        title = title.kanit(),
        titleSmall = titleSmall.kanit(),
        ghost = ghost.kanit(),
        marquee = marquee.kanit(),
        section = section.kanit(),
        itemName = itemName.kanit(),
        itemNameSmall = itemNameSmall.kanit(),
        status = status.kanit(),
        label = label.kanit(),
        switchWord = switchWord.kanit(),
        choiceWord = choiceWord.kanit(),
        nowPlayingTitle = nowPlayingTitle.kanit(),
    )
}

/** Light → Medium, Normal → SemiBold. */
private const val SPORTY_WEIGHT_STEPS = 2
