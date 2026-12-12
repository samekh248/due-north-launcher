package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.unit.dp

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
    /** − and + beside the setup numbers. */
    val StepperButton = 48.dp
    val StepperNumberWidth = 150.dp
    val StepperGap = 18.dp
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
