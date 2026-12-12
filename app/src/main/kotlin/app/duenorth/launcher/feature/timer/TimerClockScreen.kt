package app.duenorth.launcher.feature.timer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.TimerLayout
import app.duenorth.launcher.core.designsystem.TimerMotion
import app.duenorth.launcher.data.timer.ClockPhase
import app.duenorth.launcher.data.timer.TimerClock
import app.duenorth.launcher.data.timer.TimerFormat
import app.duenorth.launcher.data.timer.TimerPrefs
import app.duenorth.launcher.data.timer.TimerRun
import app.duenorth.launcher.data.timer.TimerSnapshot
import app.duenorth.launcher.data.timer.WorkoutTimer
import app.duenorth.launcher.data.timer.clock
import kotlinx.coroutines.delay

/**
 * The full-screen clock (canvas boards 3 to 8):
 *
 *   EMOM · ROUND 5 OF 12            ×      ← what's running; × goes home, still running
 *
 *              0:38                         ← big bold digits
 *              work                         ← accent while you work, calm for rest
 *        ▬▬▬▬▬▬▭▭▭▭▭▭                        ← one tick per round
 *
 *   amrap: [ +1 round ]   for time: [ done ]
 *            tap anywhere to pause
 *
 * Tap anywhere: pause (or skip the lead-in). Paused: resume or end.
 */
@Composable
internal fun TimerClockScreen(timer: WorkoutTimer, prefs: TimerPrefs) {
    val run = prefs.run ?: return
    val snapshot = rememberTimerSnapshot(run, TimerMotion.CLOCK_TICK_MS) ?: return
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion

    TimerCues(snapshot, sounds = prefs.sounds, buzz = prefs.buzz)

    // Full screen: the status and navigation bars slide away while the clock is up
    // (swipe from an edge to peek at them), and the screen stays on.
    FullScreenWhileShown()

    // Your mode's accent glows behind the clock: bright while you work, softer the rest
    // of the time. It fades between the two, so the change is calm but visible across the room.
    val working = snapshot.phase == ClockPhase.Work && !snapshot.paused
    val glow by animateFloatAsState(
        if (working) TimerMotion.GLOW_ALPHA else TimerMotion.GLOW_REST_ALPHA,
        tween(TimerMotion.GLOW_MS),
        label = "timerGlow",
    )
    // The digits keep one size for the whole workout (sized for the longest time it will show),
    // so they don't jump when 10:00 becomes 9:59.
    val template = remember(run.setup, run.leadInMs) { widestDigits(run) }

    // The last seconds of a step: each number lands with a small pulse (full motion only).
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(snapshot.shownSec, snapshot.stepIndex) {
        if (fullMotion && !snapshot.countsUp && !snapshot.paused && snapshot.phase != ClockPhase.Done && snapshot.shownSec in 1..COUNTDOWN_SECONDS) {
            pulse.snapTo(TimerMotion.PULSE_SCALE)
            pulse.animateTo(1f, tween(TimerMotion.PULSE_MS))
        }
    }

    val done = snapshot.phase == ClockPhase.Done
    Box(
        Modifier
            .fillMaxSize()
            // Tap anywhere (outside the buttons): skip the lead-in, pause, or resume.
            .pointerInput(run.paused, snapshot.phase) {
                detectTapGestures {
                    when {
                        done -> Unit
                        run.paused -> timer.resume()
                        snapshot.phase == ClockPhase.LeadIn -> timer.skipLeadIn()
                        else -> timer.pause()
                    }
                }
            },
    ) {
        // The accent washes the whole screen, over the frosted home: strongest in the
        // middle behind the digits, a little softer towards the edges, never gone.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            0f to colors.accent,
                            1f to colors.accent.copy(alpha = TimerMotion.GLOW_EDGE_FRACTION),
                            center = center,
                            radius = size.maxDimension * 0.75f,
                        ),
                        alpha = glow,
                    )
                },
        )

        // The words keep clear of the camera cutout and (when you peek at them) the system bars.
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = topLine(run, snapshot).uppercase(),
                style = type.label,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = TimerLayout.ClockTop + TimerLayout.CloseButton / 4),
            )
            // The digits take every bit of room the rest leaves, edge to edge less a little padding.
            val leadIn = snapshot.phase == ClockPhase.LeadIn
            FitDigits(
                text = digitsFor(snapshot),
                template = if (leadIn) LEAD_IN_TEMPLATE else template,
                style = if (leadIn) type.timerLeadIn else type.timerDigits,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = TimerLayout.DigitsPadding)
                    .graphicsLayer {
                        scaleX = pulse.value
                        scaleY = pulse.value
                        alpha = if (run.paused) TimerMotion.PAUSED_ALPHA else 1f
                    },
            )
            val (word, isData) = phaseWord(run, snapshot)
            Text(word, style = type.timerWord, color = if (isData) colors.accentText else colors.textSecondary, textAlign = TextAlign.Center)
            RoundTicks(snapshot, Modifier.padding(top = DueNorthLayout.StackGap))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = DueNorthLayout.ContentPadding).padding(top = DueNorthLayout.SectionGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ClockActions(timer, run, snapshot)
            }
            Spacer(Modifier.height(DueNorthLayout.ContentPaddingBottom))
        }

        if (!done) {
            CloseButton(
                onClick = timer::close,
                label = "close, the timer keeps running",
                modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = TimerLayout.ClockTop),
            )
        }
    }
}

/** "EMOM · ROUND 5 OF 12", "AMRAP · 20:00", "EMOM · GET READY". Uppercased by the caller (small caps). */
private fun topLine(run: TimerRun, snapshot: TimerSnapshot): String {
    val name = formatName(run)
    return when {
        snapshot.phase == ClockPhase.LeadIn -> "$name · get ready"
        snapshot.phase == ClockPhase.Done -> "$name · ${run.setup.summary().substringAfter(" · ")}"
        else -> roundLine(run, snapshot)?.let { "$name · $it" } ?: "$name · ${run.setup.summary().substringAfter(" · ")}"
    }
}

/** The word under the digits, and whether it's data (accent) or a quiet label. */
private fun phaseWord(run: TimerRun, snapshot: TimerSnapshot): Pair<String, Boolean> {
    val counted = run.setup.format == TimerFormat.Amrap || run.setup.format == TimerFormat.ForTime
    val rounds = run.splits.size.let { if (it == 1) "1 round" else "$it rounds" }
    return when {
        snapshot.phase == ClockPhase.Done -> "done" to true
        run.paused -> "paused" to false
        snapshot.phase == ClockPhase.LeadIn -> "starts in" to false
        snapshot.phase == ClockPhase.Rest -> "rest" to false
        counted -> (if (run.splits.isEmpty()) "go" else rounds) to true
        else -> "work" to true
    }
}

/** One tick per round: done ones in the accent, this one bright, the rest faint. Long workouts get one bar. */
@Composable
private fun RoundTicks(snapshot: TimerSnapshot, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    if (snapshot.rounds < 2 || snapshot.phase == ClockPhase.LeadIn) return
    val doneRounds = if (snapshot.phase == ClockPhase.Done) snapshot.rounds else snapshot.round - 1
    if (snapshot.rounds > TimerLayout.MAX_TICKS) {
        Box(modifier.width(TimerLayout.TickWidth * TimerLayout.MAX_TICKS).height(TimerLayout.TickHeight).clip(RoundedCornerShape(TimerLayout.TickHeight)).background(colors.text.copy(alpha = TimerMotion.TICK_OFF_ALPHA))) {
            Box(Modifier.fillMaxWidth(doneRounds.toFloat() / snapshot.rounds).height(TimerLayout.TickHeight).background(colors.accent))
        }
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(TimerLayout.TickGap)) {
        repeat(snapshot.rounds) { i ->
            val tint = when {
                i < doneRounds -> colors.accent
                i == doneRounds -> colors.text
                else -> colors.text.copy(alpha = TimerMotion.TICK_OFF_ALPHA)
            }
            Box(Modifier.width(TimerLayout.TickWidth).height(TimerLayout.TickHeight).clip(RoundedCornerShape(TimerLayout.TickHeight)).background(tint))
        }
    }
}

/** The buttons at the bottom, which change with the state. */
@Composable
private fun ClockActions(timer: WorkoutTimer, run: TimerRun, snapshot: TimerSnapshot) {
    when {
        snapshot.phase == ClockPhase.Done -> DoneSummary(timer, run, snapshot)
        run.paused -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.StackGap)) {
                PillButton("end", onClick = timer::finish, strong = false, modifier = Modifier.weight(1f))
                PillButton("resume", onClick = timer::resume, strong = true, modifier = Modifier.weight(1f))
            }
            Hint("tap anywhere to resume")
        }
        snapshot.phase == ClockPhase.LeadIn -> Hint("tap to skip the countdown")
        run.setup.format == TimerFormat.Amrap -> {
            BigButton("+1 round", onClick = timer::addRound, onLongClick = if (run.splits.isNotEmpty()) timer::undoRound else null, label = "add a round")
            val last = run.splits.takeLast(2).let { if (it.size == 2) it[1] - it[0] else it.firstOrNull() }
            Hint(last?.let { "last round ${clock((it / 1000).toInt())} · hold to undo" } ?: "tap anywhere else to pause")
        }
        run.setup.format == TimerFormat.ForTime -> {
            // Two taps to finish, so a bump mid-burpee doesn't end your workout.
            var armed by remember { mutableStateOf(false) }
            LaunchedEffect(armed) { if (armed) { delay(ARM_MS); armed = false } }
            BigButton(
                text = if (armed) "tap again to finish" else "done",
                onClick = { if (armed) timer.finish() else armed = true },
                onLongClick = null,
                label = "finish",
            )
            Hint("tap anywhere else to pause")
        }
        else -> Hint("tap anywhere to pause")
    }
}

/** The done screen's numbers and its two ways out. */
@Composable
private fun DoneSummary(timer: WorkoutTimer, run: TimerRun, snapshot: TimerSnapshot) {
    val rounds = TimerClock.roundsDone(run, snapshot)
    val lines = buildList {
        when (run.setup.format) {
            TimerFormat.Amrap, TimerFormat.ForTime -> add("rounds" to rounds.toString())
            else -> add("rounds" to "$rounds of ${snapshot.rounds}")
        }
        TimerClock.slowestSplitMs(run)?.let { add("slowest round" to clock((it / 1000).toInt())) }
        add("time" to clock((snapshot.workoutMs / 1000).toInt()))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = DueNorthLayout.ContentPadding), verticalArrangement = Arrangement.spacedBy(DueNorthLayout.SubGroupGap)) {
        lines.forEach { (what, value) ->
            Row(Modifier.fillMaxWidth()) {
                Text(what, style = DueNorthTheme.type.timerSmall, color = DueNorthTheme.colors.textSecondary, modifier = Modifier.weight(1f))
                Text(value, style = DueNorthTheme.type.timerSmall, color = DueNorthTheme.colors.text)
            }
        }
    }
    Spacer(Modifier.height(DueNorthLayout.SectionGap))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.StackGap)) {
        PillButton("again", onClick = timer::again, strong = false, modifier = Modifier.weight(1f))
        PillButton("close", onClick = timer::dismiss, strong = true, modifier = Modifier.weight(1f))
    }
}

/** The 112dp button for counting rounds or finishing: easy to hit with a sweaty hand. */
@Composable
private fun BigButton(text: String, onClick: () -> Unit, onLongClick: (() -> Unit)?, label: String) {
    val colors = DueNorthTheme.colors
    val shape = RoundedCornerShape(TimerLayout.BigButtonRadius)
    Box(
        Modifier
            .fillMaxWidth()
            .height(TimerLayout.BigButtonHeight)
            .clip(shape)
            .background(colors.text.copy(alpha = TimerMotion.BUTTON_FILL_ALPHA))
            .border(TimerLayout.PillStrokeSoft, colors.text.copy(alpha = TimerMotion.SOFT_EDGE_ALPHA), shape)
            .combinedClickable(role = Role.Button, onClickLabel = label, onLongClick = onLongClick, onLongClickLabel = onLongClick?.let { "undo the last round" }, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DueNorthTheme.type.timerWord, color = colors.text)
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = DueNorthTheme.type.status,
        color = DueNorthTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = DueNorthLayout.StackGap),
    )
}

/** Two taps to finish a for time: the second must come within this long. */
private const val ARM_MS = 2_500L

/**
 * Text grown (or shrunk) to fill its box: as wide as it can be, but never
 * taller than the box. It's sized for [template], the widest thing it will
 * show ("00:00"), so the size holds steady from second to second. With
 * tabular figures every digit is as wide as "0", so zeros measure them all.
 *
 *   ┌──────────────────────────┐
 *   │                          │
 *   │  ███  ███    ███  ███    │  ← fits the width (portrait), or the height
 *   │                          │
 *   └──────────────────────────┘
 */
@Composable
private fun FitDigits(text: String, template: String, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val probe = style.copy(fontSize = PROBE_SP.sp)
        // Only the shape of the text matters ("0:00" vs "00:00"), so this re-measures only when that changes.
        val shape = text.map { if (it.isDigit()) '0' else it }.joinToString("")
        val size = remember(shape, template, probe, measurer) {
            val a = measurer.measure(template, probe, maxLines = 1, softWrap = false).size
            val b = measurer.measure(shape, probe, maxLines = 1, softWrap = false).size
            IntSize(maxOf(a.width, b.width), maxOf(a.height, b.height))
        }
        val scale = minOf(constraints.maxWidth / size.width.toFloat(), constraints.maxHeight / size.height.toFloat()) * FIT_SAFETY
        // Lime, lit from the top left. The brush wins over any flat colour.
        val accent = DueNorthTheme.colors.accent
        val brush = remember(accent) { LitDigitsBrush(accent) }
        Text(
            text = text,
            style = probe.copy(fontSize = (PROBE_SP * scale).sp, brush = brush),
            maxLines = 1,
            softWrap = false,
            // Italic digits lean past their box on the right: draw them whole rather than clip.
            overflow = TextOverflow.Visible,
            // TalkBack reads the time out when it changes, politely, between other speech.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** The widest time this run will show, as zeros: "0:00" for an emom, "00:00" for a 20:00 amrap. */
private fun widestDigits(run: TimerRun): String {
    val steps = run.setup.steps()
    val longest = when {
        run.setup.format == TimerFormat.ForTime -> if (run.setup.capSec > 0) run.setup.capSec else OPEN_COUNT_UP_SEC
        else -> (steps.maxOf { it.lengthMs ?: 0L } / 1000).toInt()
    }
    // The done screen shows the whole workout's time; size for whichever is wider.
    val total = run.setup.totalSec() ?: longest
    return listOf(clock(longest), clock(total)).maxBy { it.length }.map { if (it.isDigit()) '0' else it }.joinToString("")
}

/** The lead-in counts 10 → 1: two digits at most. */
private const val LEAD_IN_TEMPLATE = "00"

/** For time with no cap: size for anything under an hour (it shrinks if you go past). */
private const val OPEN_COUNT_UP_SEC = 59 * 60 + 59

/** The size text is measured at before it's scaled to fit. Any size works; the ratio is what counts. */
private const val PROBE_SP = 100f

/** A hair under the exact fit, so rounding never clips the last digit. */
private const val FIT_SAFETY = 0.97f
