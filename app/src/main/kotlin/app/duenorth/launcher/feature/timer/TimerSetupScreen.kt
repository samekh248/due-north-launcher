package app.duenorth.launcher.feature.timer

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.TimerDigitLight
import app.duenorth.launcher.core.designsystem.TimerLayout
import app.duenorth.launcher.core.designsystem.TimerMotion
import app.duenorth.launcher.core.designsystem.limeOf
import app.duenorth.launcher.data.timer.SetupField
import app.duenorth.launcher.data.timer.TimerFormat
import app.duenorth.launcher.data.timer.TimerPrefs
import app.duenorth.launcher.data.timer.TimerSetup
import app.duenorth.launcher.data.timer.WorkoutTimer
import app.duenorth.launcher.data.timer.clock
import app.duenorth.launcher.data.timer.fields
import app.duenorth.launcher.data.timer.hasSaved

/**
 * Setting up a timer (canvas board 20, idea a: "big number", plus saved workouts):
 *
 *   TIMER                                       ×
 *   emom  amrap  for time  tabata  intervals        ← pick a format (scrolls sideways)
 *   start a set at the top of every interval.
 *
 *   EVERY
 *                 1:00                              ← drag up or down to change it
 *   (0:30) (1:00) (1:30) (2:00) (3:00)              ← or tap a preset
 *   ROUNDS
 *                  12
 *   (5) (8) (10) (12) (15) (20)
 *   ───────────────────────────────────────────
 *   12:00 in all · 10 s lead-in · beeps · buzz   options   ← tap: lead-in, sounds, buzz unfold
 *
 *   SAVED    (amrap · 20:00) (+ save this)          ← tap to load, hold to remove
 *   RECENT   (e3mom · 10 × 3:00)
 *
 *   (██████████████ start ██████████████)          ← solid lime, always at the bottom
 *
 * Which numbers show comes from the format (SetupField, in data/timer).
 * Every change is saved as you make it, so the widget on home always shows
 * what start will do.
 */
@Composable
internal fun TimerSetupScreen(timer: WorkoutTimer, prefs: TimerPrefs) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val setup = prefs.setup
    // Folded by default: the numbers are what you came for.
    var optionsOpen by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DueNorthLayout.ContentPadding)
                .padding(top = TimerLayout.ClockTop, bottom = TimerLayout.PillHeight + DueNorthLayout.SectionGap * 2),
            verticalArrangement = Arrangement.spacedBy(TimerLayout.SetupGap),
        ) {
            FormatPicker(setup) { format -> timer.changeSetup { it.copy(format = format) } }

            // The format's numbers, the main one biggest and lime.
            Column(verticalArrangement = Arrangement.spacedBy(TimerLayout.FieldGap)) {
                setup.format.fields().forEachIndexed { index, field ->
                    FieldBlock(
                        field = field,
                        setup = setup,
                        main = index == 0,
                        onStep = { up -> timer.changeSetup { field.step(it, up) } },
                        onPreset = { value -> timer.changeSetup { field.set(it, value) } },
                    )
                }
            }

            Column {
                OptionsLine(prefs, open = optionsOpen) { optionsOpen = !optionsOpen }
                val fullMotion = DueNorthTheme.motion.fullMotion
                AnimatedVisibility(
                    visible = optionsOpen,
                    // Reduce motion: a cross-fade, no unfolding.
                    enter = if (fullMotion) expandVertically() + fadeIn() else fadeIn(tween(TimerMotion.CLOSE_MS)),
                    exit = if (fullMotion) shrinkVertically() + fadeOut() else fadeOut(tween(TimerMotion.CLOSE_MS)),
                ) {
                    Column(
                        Modifier.padding(top = DueNorthLayout.SubGroupGap),
                        verticalArrangement = Arrangement.spacedBy(DueNorthLayout.SubGroupGap),
                    ) {
                        Choices("lead-in", listOf("10 s" to 10, "5 s" to 5, "off" to 0), prefs.leadInSec, timer::setLeadIn)
                        Choices("sounds", listOf("beeps" to true, "off" to false), prefs.sounds, timer::setSounds)
                        Choices("buzz", listOf("on" to true, "off" to false), prefs.buzz, timer::setBuzz)
                    }
                }
            }

            SavedWorkouts(prefs, onLoad = { saved -> timer.changeSetup { saved } }, onSave = timer::saveSetup, onRemove = timer::removeSaved)

            // Recent ones you haven't saved (saved ones already have their own row).
            val recent = prefs.recent.filterNot { prefs.saved.hasSaved(it) }
            if (recent.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(TimerLayout.ValueChipsGap)) {
                    Text("RECENT", style = type.label, color = colors.textSecondary)
                    ChipRow {
                        recent.forEach { item ->
                            Chip(
                                text = item.summary(),
                                picked = item.summary() == setup.summary(),
                                onClick = { timer.changeSetup { item } },
                                onClickLabel = "use this timer",
                            )
                        }
                    }
                }
            }
        }

        // Start stays put at the bottom while the rest scrolls: solid lime, the one thing to press.
        PillButton(
            text = "start",
            onClick = timer::start,
            strong = true,
            filled = true,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = DueNorthLayout.ContentPadding)
                .padding(bottom = DueNorthLayout.ContentPaddingBottom),
        )
        CloseButton(onClick = timer::close, label = "close", modifier = Modifier.align(Alignment.TopEnd).padding(top = TimerLayout.ClockTop))
    }
}

/** "TIMER", the formats in a row like a pivot (the picked one bright), and what it means. */
@Composable
private fun FormatPicker(setup: TimerSetup, onPick: (TimerFormat) -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    Column {
        Text("TIMER", style = type.label, color = colors.textSecondary, modifier = Modifier.padding(top = TimerLayout.CloseButton / 4))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = DueNorthLayout.SubGroupGap),
            horizontalArrangement = Arrangement.spacedBy(TimerLayout.FormatGap),
        ) {
            TimerFormat.entries.forEach { format ->
                val picked = format == setup.format
                Text(
                    text = format.label,
                    style = type.timerWord,
                    color = if (picked) colors.text else colors.textSecondary,
                    modifier = Modifier
                        .heightIn(min = DueNorthLayout.ChoiceMinHeight)
                        .selectable(selected = picked, role = Role.Tab) { onPick(format) },
                )
            }
        }
        Text(setup.format.about, style = type.status, color = colors.textSecondary)
    }
}

/** One number: its title, the big draggable value, an optional hint, and its presets. */
@Composable
private fun FieldBlock(field: SetupField, setup: TimerSetup, main: Boolean, onStep: (up: Boolean) -> Unit, onPreset: (Int) -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val value = field.valueOf(setup)
    val accent = colors.accent
    val brush = remember(accent) { LitDigitsBrush(accent) }
    Column(verticalArrangement = Arrangement.spacedBy(TimerLayout.ValueChipsGap)) {
        Text(field.label.uppercase(), style = type.label, color = colors.textSecondary)
        DragNumber(
            label = field.label,
            value = value,
            text = field::presetLabel,
            // The main number is lime and lit from the top left, like the clock it starts.
            style = if (main) type.timerSetupBig.copy(brush = brush) else type.timerSetupSecond.copy(color = colors.text),
            onStep = onStep,
        )
        hintFor(field, setup)?.let { Text(it, style = type.status, color = colors.textSecondary) }
        ChipRow {
            field.presets.forEach { preset ->
                Chip(
                    text = field.presetLabel(preset),
                    picked = preset == value,
                    onClick = { onPreset(preset) },
                    onClickLabel = "set ${field.label} to ${field.presetLabel(preset)}",
                )
            }
        }
    }
}

/** The odd field that needs a word of explanation under its number. */
private fun hintFor(field: SetupField, setup: TimerSetup): String? = when (field) {
    SetupField.Cap -> if (setup.capSec == 0) "runs until you tap done" else "stops at ${clock(setup.capSec)} if you're not done"
    SetupField.Every -> setup.emomName().takeIf { it != "emom" }?.let { "that's $it" }
    else -> null
}

/**
 * A big number you change by dragging: up makes it bigger, down smaller, one
 * step per [TimerLayout.DragNotch] of finger travel, with a light tick each step.
 * The old value slides away in the direction you're dragging.
 *
 * TalkBack can't drag, so the number also offers "more" and "less" actions
 * (swipe up or down with one finger, or the actions menu).
 */
@Composable
private fun DragNumber(label: String, value: Int, text: (Int) -> String, style: TextStyle, onStep: (up: Boolean) -> Unit) {
    val view = LocalView.current
    val notchPx = with(LocalDensity.current) { TimerLayout.DragNotch.toPx() }
    // pointerInput below is set up once; rememberUpdatedState lets it call the newest onStep.
    val step by rememberUpdatedState(onStep)
    var travel by remember { mutableFloatStateOf(0f) }
    val fullMotion = DueNorthTheme.motion.fullMotion

    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val up = targetState > initialState
            if (fullMotion) {
                // Bigger numbers come in from below (you dragged up), smaller from above.
                (slideInVertically(tween(TimerMotion.NOTCH_MS)) { height -> if (up) height / 3 else -height / 3 } + fadeIn(tween(TimerMotion.NOTCH_MS)))
                    .togetherWith(slideOutVertically(tween(TimerMotion.NOTCH_MS)) { height -> if (up) -height / 3 else height / 3 } + fadeOut(tween(TimerMotion.NOTCH_MS)))
            } else {
                fadeIn(tween(TimerMotion.NOTCH_MS)).togetherWith(fadeOut(tween(TimerMotion.NOTCH_MS)))
            }
        },
        label = "setupNumber",
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { travel = 0f },
                    onDragCancel = { travel = 0f },
                ) { change, dragAmount ->
                    change.consume() // the drag is ours: the screen doesn't scroll under it
                    travel -= dragAmount // screen y grows downwards, so up is negative
                    while (travel >= notchPx) {
                        travel -= notchPx
                        step(true)
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    while (travel <= -notchPx) {
                        travel += notchPx
                        step(false)
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = "$label, ${text(value)}"
                customActions = listOf(
                    CustomAccessibilityAction("more") { step(true); true },
                    CustomAccessibilityAction("less") { step(false); true },
                )
            },
    ) { shown ->
        // autoSize: full size when it fits, a step smaller when it doesn't (a 1:30:00 cap).
        BasicText(
            text = text(shown),
            style = style,
            maxLines = 1,
            softWrap = false,
            // The italic leans past its box on the right: draw it whole.
            overflow = TextOverflow.Visible,
            autoSize = TextAutoSize.StepBased(minFontSize = TimerLayout.SetupNumberMinSize, maxFontSize = style.fontSize),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * "12:00 in all · 10 s lead-in · beeps · buzz      options": everything you
 * rarely change, in one line. Tap it to unfold the choices.
 */
@Composable
private fun OptionsLine(prefs: TimerPrefs, open: Boolean, onToggle: () -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val total = prefs.setup.totalSec()?.let { "${clock(it)} in all" } ?: "counts up"
    val leadIn = if (prefs.leadInSec == 0) "no lead-in" else "${prefs.leadInSec} s lead-in"
    val summary = listOf(total, leadIn, if (prefs.sounds) "beeps" else "silent", if (prefs.buzz) "buzz" else "no buzz").joinToString(" · ")
    Column {
        Box(Modifier.fillMaxWidth().height(DueNorthLayout.Hairline).background(colors.hairline))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = DueNorthLayout.ChoiceMinHeight)
                .selectable(selected = open, role = Role.Button, onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.SubGroupGap),
        ) {
            Text(summary, style = type.status, color = colors.textSecondary, maxLines = 2, modifier = Modifier.weight(1f))
            Text(if (open) "done" else "options", style = type.timerSmall, color = colors.text)
        }
    }
}

/**
 * SAVED: your workouts as chips. Tap one to load it, hold one to remove it.
 * The last chip saves what's on screen (it hides once that's saved).
 */
@Composable
private fun SavedWorkouts(prefs: TimerPrefs, onLoad: (TimerSetup) -> Unit, onSave: () -> Unit, onRemove: (TimerSetup) -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val view = LocalView.current
    val setup = prefs.setup
    Column(verticalArrangement = Arrangement.spacedBy(TimerLayout.ValueChipsGap)) {
        Text("SAVED", style = type.label, color = colors.textSecondary)
        ChipRow {
            prefs.saved.forEach { saved ->
                Chip(
                    text = saved.summary(),
                    picked = saved.summary() == setup.summary(),
                    onClick = { onLoad(saved) },
                    onClickLabel = "use this workout",
                    onLongClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onRemove(saved)
                    },
                    onLongClickLabel = "remove from saved",
                )
            }
            if (!prefs.saved.hasSaved(setup)) {
                Chip(text = "+ save this", picked = false, onClick = onSave, onClickLabel = "save this workout")
            }
        }
        if (prefs.saved.isNotEmpty()) Text("hold one to remove it", style = type.status, color = colors.textSecondary)
    }
}

/** Chips in a row that scrolls sideways when they don't fit. */
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TimerLayout.ChipGap),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** A rounded word to tap: outlined, or solid lime when it's the current value. */
@Composable
private fun Chip(
    text: String,
    picked: Boolean,
    onClick: () -> Unit,
    onClickLabel: String,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val colors = DueNorthTheme.colors
    val shape = RoundedCornerShape(TimerLayout.ChipHeight / 2)
    Box(
        Modifier
            .heightIn(min = TimerLayout.ChipHeight)
            .clip(shape)
            .then(
                if (picked) {
                    Modifier.background(limeOf(colors.accent))
                } else {
                    Modifier.border(TimerLayout.PillStrokeSoft, colors.text.copy(alpha = TimerMotion.SOFT_EDGE_ALPHA), shape)
                },
            )
            .combinedClickable(
                role = Role.Button,
                onClickLabel = onClickLabel,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
                onClick = onClick,
            )
            .padding(horizontal = TimerLayout.ChipPaddingHorizontal),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DueNorthTheme.type.timerSmall, color = if (picked) TimerDigitLight.OnLime else colors.text, maxLines = 1)
    }
}

/** A title and a few words to pick from; the picked word is bright. */
@Composable
private fun <T> Choices(title: String, options: List<Pair<String, T>>, current: T, onPick: (T) -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TimerLayout.FormatGap)) {
        Text(title.uppercase(), style = type.label, color = colors.textSecondary, modifier = Modifier.width(TimerLayout.ChoiceLabelWidth))
        options.forEach { (word, value) ->
            val picked = value == current
            Text(
                text = word,
                style = type.timerSmall,
                color = if (picked) colors.accentText else colors.textSecondary,
                modifier = Modifier
                    .heightIn(min = DueNorthLayout.ChoiceMinHeight)
                    .selectable(selected = picked, role = Role.RadioButton) { onPick(value) }
                    .padding(vertical = DueNorthLayout.RowPaddingVertical),
            )
        }
    }
}
