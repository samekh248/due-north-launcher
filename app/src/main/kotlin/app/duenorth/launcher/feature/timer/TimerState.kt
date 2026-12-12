package app.duenorth.launcher.feature.timer

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.data.timer.ClockPhase
import app.duenorth.launcher.data.timer.TimerClock
import app.duenorth.launcher.data.timer.TimerFormat
import app.duenorth.launcher.data.timer.TimerRun
import app.duenorth.launcher.data.timer.TimerSnapshot
import app.duenorth.launcher.data.timer.clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

/**
 * Where [run] is right now, re-read every [tickMs] while it's going.
 *
 * collectAsStateWithLifecycle: the ticking stops while Due North is in the
 * background (no wasted battery), and picks up at the right time when you
 * come back, because the clock is worked out from timestamps (TimerClock),
 * not from counting ticks.
 */
@Composable
internal fun rememberTimerSnapshot(run: TimerRun?, tickMs: Long): TimerSnapshot? {
    val steps = remember(run?.setup) { run?.setup?.steps().orEmpty() }
    val ticks = remember(run, tickMs) {
        flow {
            if (run == null) return@flow
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val snapshot = TimerClock.at(run, now, steps)
                emit(snapshot)
                // Paused or over: nothing changes until you tap, so stop re-reading.
                if (run.paused || snapshot.phase == ClockPhase.Done) break
                delay(tickMs)
            }
        }
    }
    val initial = remember(run) { run?.let { TimerClock.at(it, SystemClock.elapsedRealtime(), steps) } }
    val snapshot by ticks.collectAsStateWithLifecycle(initialValue = initial)
    return snapshot
}

/** "EMOM", "E2MOM", "AMRAP"…: the format as the clock's small-caps line names it. */
internal fun formatName(run: TimerRun): String =
    if (run.setup.format == TimerFormat.Emom) run.setup.emomName() else run.setup.format.label

/** The digits for a snapshot: "0:38", or the count before the start ("7"). */
internal fun digitsFor(snapshot: TimerSnapshot): String = when (snapshot.phase) {
    ClockPhase.LeadIn -> snapshot.shownSec.toString()
    ClockPhase.Done -> clock((snapshot.workoutMs / 1000).toInt())
    else -> clock(snapshot.shownSec)
}

/** "round 5 of 12", or null where rounds aren't counted by the clock. */
internal fun roundLine(run: TimerRun, snapshot: TimerSnapshot): String? = when {
    run.setup.format == TimerFormat.Amrap || run.setup.format == TimerFormat.ForTime -> null
    snapshot.phase == ClockPhase.LeadIn -> null
    else -> "round ${snapshot.round} of ${snapshot.rounds}"
}

/** The status line under home's widget while a timer is out. */
internal fun widgetLine(run: TimerRun, snapshot: TimerSnapshot): String {
    val counted = run.splits.size.let { if (it == 1) "1 round" else "$it rounds" }
    val where = roundLine(run, snapshot) ?: if (run.splits.isNotEmpty()) counted else formatName(run)
    return when {
        snapshot.phase == ClockPhase.Done -> "done · ${run.setup.summary()}"
        snapshot.paused -> "paused · $where"
        snapshot.phase == ClockPhase.LeadIn -> "starts in ${snapshot.shownSec} · ${run.setup.summary()}"
        snapshot.phase == ClockPhase.Rest -> "$where · rest"
        roundLine(run, snapshot) != null -> "$where · work"
        else -> where
    }
}
