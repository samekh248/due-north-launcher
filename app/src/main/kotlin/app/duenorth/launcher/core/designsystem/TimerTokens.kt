package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Sizes and timings for the workout timer (feature/timer, canvas "Workout timer").
 *
 *   home                         full screen
 *   ┌──────────────────┐         ┌──────────────────┐
 *   │ ◷ timer          │  tap    │ EMOM · ROUND 5/12│
 *   │   12:00          │ ──────▶ │                  │
 *   │   emom · 12 × 1:00│        │      0:38        │  ← timerDigits
 *   └──────────────────┘         │      work        │  ← timerWord, accent
 *                                │ ▬▬▬▬▬▬▭▭▭▭▭▭     │  ← round ticks, over an accent wash
 *                                └──────────────────┘
 */
object TimerLayout {
    /** Space between the widget's name, digits and status line. */
    val WidgetGap = 2.dp
    /** The thin progress line under a running widget. */
    val WidgetBar = 3.dp
    val WidgetBarTop = 8.dp
    /** Top of the full-screen clock's small-caps line, under the status bar. */
    val ClockTop = 24.dp
    /** One round tick under the clock. */
    val TickWidth = 18.dp
    val TickHeight = 4.dp
    val TickGap = 6.dp
    /** Above this many rounds, the ticks become one long bar (they'd not fit). */
    const val MAX_TICKS = 16
    /** The big "+1 round" / "done" button. */
    val BigButtonHeight = 112.dp
    val BigButtonRadius = 28.dp
    /** Pill buttons: start, again, close, end, resume. */
    val PillHeight = 58.dp
    val PillStroke = 2.dp
    val PillStrokeSoft = 1.2.dp
    /** Setup's big numbers: how far a drag goes for one notch up or down. */
    val DragNotch = 18.dp
    /** Preset and saved-workout chips. */
    val ChipHeight = 44.dp
    val ChipPaddingHorizontal = 16.dp
    val ChipGap = 8.dp
    /** Space between a big number and its chips, and between field blocks. */
    val ValueChipsGap = 10.dp
    val FieldGap = 28.dp
    /** The smallest a setup number shrinks to when it doesn't fit (a 1:30:00 cap). */
    val SetupNumberMinSize = 28.sp
    /** Width of the small-caps titles beside the options (lead-in, sounds, buzz). */
    val ChoiceLabelWidth = 96.dp
    /** Space between the setup's groups. */
    val SetupGap = 26.dp
    /** Gap between the format words at the top of setup. */
    val FormatGap = 22.dp
    /** Close (×) in the corner. */
    val CloseButton = 48.dp
    val CloseGlyph = 22.dp
    val CloseStroke = 1.6.dp
    /** The clock's digits fill the screen's width (or height) less this, on each side. */
    val DigitsPadding = 12.dp
}

object TimerMotion {
    /** The timer opening over home: a short rise and fade (reduce motion: fade only). */
    const val OPEN_MS = 300
    const val CLOSE_MS = 180
    const val OPEN_START_SCALE = 0.94f
    /** Work ↔ rest: the glow fades in and out, so you can tell from across the room. */
    const val GLOW_MS = 300
    const val GLOW_ALPHA = 0.30f
    /** Rest, lead-in, paused, done: the green stays, just softer. */
    const val GLOW_REST_ALPHA = 0.14f
    /** The wash at the screen's edges, as a share of its strength in the middle. */
    const val GLOW_EDGE_FRACTION = 0.6f
    /** The last 3 seconds of a round: each number lands with a small pulse. */
    /** A big setup number sliding to its next value as you drag. */
    const val NOTCH_MS = 120
    const val PULSE_SCALE = 1.06f
    const val PULSE_MS = 220
    /** How often the full-screen clock re-reads the time. Fast, so tenths never feel late. */
    const val CLOCK_TICK_MS = 50L
    /** How often home's widget re-reads it: whole seconds are all it shows. */
    const val WIDGET_TICK_MS = 250L
    /** Paused: the digits dim to this. */
    const val PAUSED_ALPHA = 0.45f
    /** Lines that are secondary on the clock (hints, labels). */
    const val HINT_ALPHA = 0.62f
    const val TICK_OFF_ALPHA = 0.18f
    const val BUTTON_FILL_ALPHA = 0.06f
    const val SOFT_EDGE_ALPHA = 0.30f
    /** Beeps (ToneGenerator volume, 0–100) and their lengths. */
    const val BEEP_VOLUME = 90
    const val SHORT_BEEP_MS = 120
    const val LONG_BEEP_MS = 450
}

/*
 * How the countdown digits are coloured (canvas board 18, option "e5b3"):
 * lime, lit from the top left.
 *
 *   ╲ white  ── a thin highlight on the top-left corner
 *    ╲ lime  ── the mode's accent, pushed towards lime so it pops off the green wash
 *     ╲ gray ── a touch of lowlight at the very bottom right
 *
 * The digits are data (the time), so the accent is allowed here.
 */
object TimerDigitLight {
    /** The gradient's direction, CSS style: 0 = up, 90 = right, 180 = down. 160 = down and a little right. */
    const val ANGLE_DEG = 160f
    val Highlight = Color(0xFFFFFFFF)
    val Lowlight = Color(0xFF8E939C)
    /** Text on a lime fill (the start button, a picked chip): near-black so it reads in sunlight. */
    val OnLime = Color(0xFF16181D)
    /** Mixed into the accent so it reads as bright lime (or a brighter orange, pink, blue in other modes). */
    val Boost = Color(0xFFE8FF3A)
    const val BOOST_FRACTION = 0.30f
    /** Where each colour sits along the gradient, 0 = top-left corner, 1 = bottom-right. */
    const val HIGHLIGHT_STOP = 0.07f
    const val ACCENT_START = 0.22f
    const val ACCENT_END = 0.72f
}

/** The mode's accent pushed towards lime: the digits' main colour, the start button's fill,
 *  and workout home's scrolling text (see [SportyWords]). */
fun limeOf(accent: Color): Color = lerp(accent, TimerDigitLight.Boost, TimerDigitLight.BOOST_FRACTION)

/*
 * Workout home's two big background words (canvas board 21, option "b"):
 *
 *   ┌──────────────────────────────┐
 *   │ push · pull · legs           │ ← scrolling text: lime (the timer digits' colour)
 *   │ saturday                     │ ← day word: the mode's green
 *   │   timer                      │
 *   │   0:38                       │
 *
 * Everywhere else they're faint white (colors.ghost / colors.marquee). Here they
 * take the mode's colour, a little stronger than the white so the colour reads,
 * but still well behind the rows. Both follow the mode's accent, so a workout
 * mode you've set to orange gets orange and a brighter orange.
 *
 * The day word and your scrolling text are data (today, your words), so the
 * accent is allowed here.
 */
object SportyWords {
    /** Opacity of the day word, in the mode's accent. (White ghost: 0.06.) */
    const val DAY_ALPHA = 0.22f
    /** Opacity of the scrolling text, in limeOf(accent). (White marquee: 0.11.) */
    const val MARQUEE_ALPHA = 0.30f

    fun day(accent: Color): Color = accent.copy(alpha = DAY_ALPHA)
    fun marquee(accent: Color): Color = limeOf(accent).copy(alpha = MARQUEE_ALPHA)
}
