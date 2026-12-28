package app.duenorth.launcher.feature.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.RowDecode
import app.duenorth.launcher.core.designsystem.TimerLayout
import app.duenorth.launcher.core.designsystem.TimerMotion
import app.duenorth.launcher.core.designsystem.components.DecodingText
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.revealLight
import app.duenorth.launcher.data.timer.ClockPhase
import app.duenorth.launcher.data.timer.clock

/**
 * The timer's row on home (canvas boards 1 and 9). No name: the clock icon,
 * as tall as the whole widget, says what it is, and the digits do the talking.
 *
 *   ┌────┐ --:--                       ← nothing running or paused
 *   │ ◷  │ emom · 12 × 1:00 · tap to start
 *   └────┘
 *
 *   ┌────┐ 0:38                        ← live, while it runs
 *   │ ◷  │ round 5 of 12 · work
 *   └────┘ ▬▬▬▬▬▭▭▭▭▭                  ← this round so far
 *
 * Tap: setup, or the full-screen clock while a timer is out.
 * Press and hold: home's usual "hide from home" menu (HomeScreen).
 */
@Composable
fun TimerWidget(
    iconTint: Color,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The words arrive as alien symbols (settings › look › matrix text). Null = plain text. */
    decode: RowDecode? = null,
) {
    val timer = appContainer().workoutTimer
    val prefs by timer.prefs.collectAsStateWithLifecycle()
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val run = prefs.run
    val snapshot = rememberTimerSnapshot(run, TimerMotion.WIDGET_TICK_MS)

    val digits = when {
        run != null && snapshot != null -> if (snapshot.phase == ClockPhase.LeadIn) clock(snapshot.shownSec) else digitsFor(snapshot)
        // Nothing running or paused: a blank clock face, so a time only shows when one is live.
        else -> IDLE_DIGITS
    }
    val line = if (run != null && snapshot != null) widgetLine(run, snapshot) else "${prefs.setup.summary()} · tap to start"
    val showBar = snapshot != null && !snapshot.countsUp && snapshot.phase in setOf(ClockPhase.Work, ClockPhase.Rest)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.RowMinHeight)
            .revealLight()
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (run != null) "open the timer" else "set up the timer",
                onLongClick = onLongClick,
                onLongClickLabel = onLongClick?.let { "more options" },
                onClick = timer::openFromHome,
            )
            // One sentence for TalkBack instead of three separate bits.
            .semantics(mergeDescendants = true) { contentDescription = if (run != null) "timer, $digits, $line" else "timer, not running, $line" }
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.RowPaddingVertical)
            // IntrinsicSize.Min makes the row exactly as tall as its text, so the
            // icon's fillMaxHeight below means "as tall as the text", not "the whole screen".
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.IconGap),
    ) {
        // A square as tall as the digits, status line (and progress bar) together.
        Icon(
            imageVector = DueNorthIcons.Timer,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.fillMaxHeight().aspectRatio(1f),
        )
        Column(verticalArrangement = Arrangement.spacedBy(TimerLayout.WidgetGap)) {
            DecodingText(digits, style = type.timerNumber, color = colors.text, decode = decode)
            // The status line is data, so it's in the accent.
            DecodingText(line, style = type.status, color = colors.accentText, decode = decode)
            if (showBar && snapshot != null) {
                Box(
                    Modifier
                        .padding(top = TimerLayout.WidgetBarTop)
                        .fillMaxWidth()
                        .height(TimerLayout.WidgetBar)
                        .clip(RoundedCornerShape(TimerLayout.WidgetBar))
                        .background(colors.text.copy(alpha = TimerMotion.TICK_OFF_ALPHA)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(snapshot.stepProgress.coerceIn(0f, 1f))
                            .height(TimerLayout.WidgetBar)
                            .background(colors.accent),
                    )
                }
            }
        }
    }
}

/** The widget's time when no timer is running or paused. */
private const val IDLE_DIGITS = "--:--"
