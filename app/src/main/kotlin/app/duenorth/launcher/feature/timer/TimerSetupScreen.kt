package app.duenorth.launcher.feature.timer

import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.TimerLayout
import app.duenorth.launcher.core.designsystem.TimerMotion
import app.duenorth.launcher.data.timer.TimerFormat
import app.duenorth.launcher.data.timer.TimerPrefs
import app.duenorth.launcher.data.timer.TimerSetup
import app.duenorth.launcher.data.timer.WorkoutTimer
import app.duenorth.launcher.data.timer.clock
import app.duenorth.launcher.data.timer.timeStep

/**
 * Setting up a timer (canvas board 2):
 *
 *   TIMER                                   ×
 *   for time  amrap  emom  tabata  intervals    ← pick a format (scrolls sideways)
 *   every minute on the minute. do the work…
 *
 *   EVERY        (−)  1:00  (+)
 *   ROUNDS       (−)   12   (+)                 ← only what this format needs
 *
 *   LEAD-IN   10 s  5 s  off
 *   SOUNDS    beeps  off        BUZZ  on  off
 *
 *   RECENT    amrap · 20:00 …                   ← tap to load one
 *
 *   (               start               )
 *
 * Every change is saved as you make it, so the widget on home always shows
 * what start will do.
 */
@Composable
internal fun TimerSetupScreen(timer: WorkoutTimer, prefs: TimerPrefs) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val setup = prefs.setup
    fun change(transform: (TimerSetup) -> TimerSetup) = timer.changeSetup(transform)

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DueNorthLayout.ContentPadding)
                .padding(top = TimerLayout.ClockTop, bottom = TimerLayout.PillHeight + DueNorthLayout.SectionGap),
            verticalArrangement = Arrangement.spacedBy(TimerLayout.SetupGap),
        ) {
            Column {
                Text("TIMER", style = type.label, color = colors.textSecondary, modifier = Modifier.padding(top = TimerLayout.CloseButton / 4))
                // The formats read left to right like a pivot; the picked one is bright.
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
                                .selectable(selected = picked, role = Role.Tab) { change { it.copy(format = format) } },
                        )
                    }
                }
                Text(setup.format.about, style = type.status, color = colors.textSecondary)
            }

            when (setup.format) {
                TimerFormat.ForTime -> Stepper(
                    label = "time cap",
                    value = if (setup.capSec == 0) "none" else clock(setup.capSec),
                    hint = if (setup.capSec == 0) "runs until you tap done" else "stops at ${clock(setup.capSec)} if you're not done",
                    onLess = { change { it.copy(capSec = if (it.capSec <= TimerSetup.MIN_SEC) 0 else timeStep(it.capSec, up = false)) } },
                    onMore = { change { it.copy(capSec = if (it.capSec == 0) TimerSetup.MIN_SEC * 6 else timeStep(it.capSec, up = true)) } },
                )
                TimerFormat.Amrap -> Stepper(
                    label = "time",
                    value = clock(setup.amrapSec),
                    hint = "as many rounds as you can in ${clock(setup.amrapSec)}",
                    onLess = { change { it.copy(amrapSec = timeStep(it.amrapSec, up = false)) } },
                    onMore = { change { it.copy(amrapSec = timeStep(it.amrapSec, up = true)) } },
                )
                TimerFormat.Emom -> {
                    Stepper(
                        label = "every",
                        value = clock(setup.everySec),
                        hint = if (setup.emomName() == "emom") "2:00 makes it e2mom, 3:00 e3mom" else "that's ${setup.emomName()}",
                        onLess = { change { it.copy(everySec = timeStep(it.everySec, up = false)) } },
                        onMore = { change { it.copy(everySec = timeStep(it.everySec, up = true)) } },
                    )
                    RoundsStepper(setup.emomRounds, setup) { rounds -> change { it.copy(emomRounds = rounds) } }
                }
                TimerFormat.Tabata -> RoundsStepper(setup.tabataRounds, setup) { rounds -> change { it.copy(tabataRounds = rounds) } }
                TimerFormat.Intervals -> {
                    Stepper(
                        label = "work",
                        value = clock(setup.workSec),
                        onLess = { change { it.copy(workSec = timeStep(it.workSec, up = false)) } },
                        onMore = { change { it.copy(workSec = timeStep(it.workSec, up = true)) } },
                    )
                    Stepper(
                        label = "rest",
                        value = if (setup.restSec == 0) "none" else clock(setup.restSec),
                        onLess = { change { it.copy(restSec = if (it.restSec <= 5) 0 else timeStep(it.restSec, up = false)) } },
                        onMore = { change { it.copy(restSec = timeStep(it.restSec, up = true)) } },
                    )
                    RoundsStepper(setup.intervalRounds, setup) { rounds -> change { it.copy(intervalRounds = rounds) } }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(DueNorthLayout.SubGroupGap)) {
                Choices("lead-in", listOf("10 s" to 10, "5 s" to 5, "off" to 0), prefs.leadInSec, timer::setLeadIn)
                Choices("sounds", listOf("beeps" to true, "off" to false), prefs.sounds, timer::setSounds)
                Choices("buzz", listOf("on" to true, "off" to false), prefs.buzz, timer::setBuzz)
            }

            if (prefs.recent.isNotEmpty()) {
                Column {
                    Text("RECENT", style = type.label, color = colors.textSecondary)
                    prefs.recent.forEach { recent ->
                        Text(
                            text = recent.summary(),
                            style = type.timerSmall,
                            color = if (recent == setup) colors.text else colors.textSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DueNorthLayout.ChoiceMinHeight)
                                .clickable(role = Role.Button, onClickLabel = "use this timer") { change { recent } }
                                .padding(vertical = DueNorthLayout.RowPaddingVertical),
                        )
                    }
                }
            }
        }

        // Start stays put at the bottom while the rest scrolls.
        PillButton(
            text = "start",
            onClick = timer::start,
            strong = true,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = DueNorthLayout.ContentPadding)
                .padding(bottom = DueNorthLayout.ContentPaddingBottom),
        )
        CloseButton(onClick = timer::close, label = "close", modifier = Modifier.align(Alignment.TopEnd).padding(top = TimerLayout.ClockTop))
    }
}

@Composable
private fun RoundsStepper(rounds: Int, setup: TimerSetup, onChange: (Int) -> Unit) {
    Stepper(
        label = "rounds",
        value = rounds.toString(),
        hint = setup.totalSec()?.let { "${clock(it)} in all" },
        onLess = { onChange((rounds - 1).coerceAtLeast(1)) },
        onMore = { onChange((rounds + 1).coerceAtMost(TimerSetup.MAX_ROUNDS)) },
    )
}

/** A number with − and + beside it. TalkBack hears "rounds, 12". */
@Composable
private fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit, hint: String? = null) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    Column {
        Text(label.uppercase(), style = type.label, color = colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TimerLayout.StepperGap)) {
            RoundButton("−", "less $label", onLess)
            // autoSize: drawn at the full size when it fits, a step smaller when it doesn't
            // (a 1:30:00 cap), so the number is never cut off.
            BasicText(
                value,
                style = type.timerNumber.copy(color = colors.text, textAlign = TextAlign.Center),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = TimerLayout.StepperNumberMinSize,
                    maxFontSize = type.timerNumber.fontSize,
                ),
                modifier = Modifier.width(TimerLayout.StepperNumberWidth).semantics { contentDescription = "$label, $value" },
            )
            RoundButton("+", "more $label", onMore)
        }
        if (hint != null) Text(hint, style = type.status, color = colors.textSecondary)
    }
}

@Composable
private fun RoundButton(glyph: String, label: String, onClick: () -> Unit) {
    val colors = DueNorthTheme.colors
    Box(
        Modifier
            .size(TimerLayout.StepperButton)
            .clip(CircleShape)
            .border(TimerLayout.PillStrokeSoft, colors.text.copy(alpha = TimerMotion.SOFT_EDGE_ALPHA), CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, style = DueNorthTheme.type.timerWord, color = colors.text)
    }
}

/** A title and a few words to pick from; the picked word is bright. */
@Composable
private fun <T> Choices(title: String, options: List<Pair<String, T>>, current: T, onPick: (T) -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TimerLayout.FormatGap)) {
        Text(title.uppercase(), style = type.label, color = colors.textSecondary, modifier = Modifier.width(TimerLayout.StepperNumberWidth / 2))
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
