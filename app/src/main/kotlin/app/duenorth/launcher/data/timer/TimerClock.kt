package app.duenorth.launcher.data.timer

import kotlinx.serialization.Serializable

/*
 * The clock never counts ticks. It remembers *when* you started and works
 * out where you are from the time now:
 *
 *   started ──── lead-in ────┬─ step 1 ─┬─ step 2 ─┬─ … ─┬─ done
 *   (startedAt)              │          │          │     │
 *                            elapsed − lead-in − time paused = how far in
 *
 * So it stays exact if you leave the app, lock the phone, or a frame drops:
 * nothing can "miss a tick". The times come from SystemClock.elapsedRealtime(),
 * which keeps counting while the phone sleeps and never jumps when the
 * wall-clock time changes (time zones, daylight saving).
 *
 * Pure Kotlin: [TimerClock.at] is a function of (run, now), so it's unit-tested.
 */

/**
 * One timer, running, paused or finished. Saved (TimerStore), so a timer
 * survives Android closing the app in the background.
 */
@Serializable
data class TimerRun(
    val setup: TimerSetup,
    /** The countdown before the first step (10 s, 5 s or none). */
    val leadInMs: Long,
    /** elapsedRealtime() when you tapped start. */
    val startedAt: Long,
    /** Set while paused: when the pause began. */
    val pausedAt: Long? = null,
    /** All earlier pauses, added up. */
    val pausedTotalMs: Long = 0,
    /** Amrap and for time: how far into the workout you were at each "+1 round". */
    val splits: List<Long> = emptyList(),
    /** Set when it's over early: you tapped done (for time) or ended it. */
    val finishedAt: Long? = null,
) {
    val paused: Boolean get() = pausedAt != null && finishedAt == null

    /** Time on the clock since start, not counting pauses. */
    fun elapsedMs(now: Long): Long = ((finishedAt ?: pausedAt ?: now) - startedAt - pausedTotalMs).coerceAtLeast(0)

    /** How far into the workout itself (after the lead-in). */
    fun workoutMs(now: Long): Long = (elapsedMs(now) - leadInMs).coerceAtLeast(0)

    fun pause(now: Long): TimerRun = if (paused || finishedAt != null) this else copy(pausedAt = now)

    fun resume(now: Long): TimerRun = pausedAt?.let { copy(pausedAt = null, pausedTotalMs = pausedTotalMs + (now - it)) } ?: this

    /** Ends it now. A paused timer ends where it was paused. */
    fun finish(now: Long): TimerRun = if (finishedAt != null) this else copy(finishedAt = pausedAt ?: now)

    /** "+1 round": remembers how far in you were. Only once the workout has started. */
    fun addRound(now: Long): TimerRun =
        if (paused || finishedAt != null || elapsedMs(now) < leadInMs) this else copy(splits = splits + workoutMs(now))

    fun undoRound(): TimerRun = copy(splits = splits.dropLast(1))

    /** Skips what's left of the lead-in (tap during the 3-2-1). */
    fun skipLeadIn(now: Long): TimerRun {
        val left = leadInMs - elapsedMs(now)
        return if (left <= 0 || paused) this else copy(startedAt = startedAt - left)
    }
}

enum class ClockPhase { LeadIn, Work, Rest, Done }

/** What the clock shows right now. */
data class TimerSnapshot(
    val phase: ClockPhase,
    /** Which step (0-based); -1 during the lead-in. Changes = a new step began (beep). */
    val stepIndex: Int,
    val round: Int,
    val rounds: Int,
    /** What the big digits show: time left in this step, or time so far when counting up. */
    val shownMs: Long,
    /** 0 → 1 through this step (the widget's progress line). */
    val stepProgress: Float,
    /** How far into the workout (after the lead-in), for the done screen. */
    val workoutMs: Long,
    /** For time counts up; everything else counts down. */
    val countsUp: Boolean,
    val paused: Boolean,
) {
    /** Whole seconds the digits show, rounded the way a clock reads: up when counting down. */
    val shownSec: Int get() = if (countsUp) (shownMs / 1000).toInt() else ((shownMs + 999) / 1000).toInt()
}

object TimerClock {
    /** Where [run] is at [now] (elapsedRealtime). */
    fun at(run: TimerRun, now: Long, steps: List<TimerStep> = run.setup.steps()): TimerSnapshot {
        val rounds = run.setup.rounds
        val countsUp = run.setup.format == TimerFormat.ForTime
        val elapsed = run.elapsedMs(now)
        val ended = run.finishedAt != null
        val total = steps.sumOf { it.lengthMs ?: Long.MAX_VALUE / 4 }

        // Still counting down to the start.
        if (elapsed < run.leadInMs && !ended) {
            return TimerSnapshot(
                ClockPhase.LeadIn, -1, 0, rounds, shownMs = run.leadInMs - elapsed,
                stepProgress = elapsed.toFloat() / run.leadInMs, workoutMs = 0, countsUp = false, paused = run.paused,
            )
        }

        val workout = (elapsed - run.leadInMs).coerceAtLeast(0)
        if (ended || workout >= total) return done(run, workout.coerceAtMost(total), steps, rounds, countsUp)

        // Walk the steps until we find the one we're in.
        var into = workout
        steps.forEachIndexed { index, step ->
            val length = step.lengthMs
            if (length == null || into < length) {
                val shown = if (countsUp || length == null) into else length - into
                val progress = if (length == null) 0f else into.toFloat() / length
                val phase = if (step.kind == StepKind.Rest) ClockPhase.Rest else ClockPhase.Work
                return TimerSnapshot(phase, index, step.round, rounds, shown, progress, workout, countsUp, run.paused)
            }
            into -= length
        }
        return done(run, workout, steps, rounds, countsUp)
    }

    private fun done(run: TimerRun, workout: Long, steps: List<TimerStep>, rounds: Int, countsUp: Boolean) = TimerSnapshot(
        ClockPhase.Done, steps.size, roundAt(steps, workout), rounds,
        shownMs = workout, stepProgress = 1f, workoutMs = workout, countsUp = countsUp, paused = false,
    )

    /** The round that was running [workout] ms in (the last one, once it's all over). */
    private fun roundAt(steps: List<TimerStep>, workout: Long): Int {
        var into = workout
        for (step in steps) {
            val length = step.lengthMs ?: return step.round
            if (into < length) return step.round
            into -= length
        }
        return steps.lastOrNull()?.round ?: 1
    }

    /**
     * The rounds you actually finished, for the done screen. Rounds you
     * counted yourself (amrap, for time) come from your taps; the rest from the clock.
     */
    fun roundsDone(run: TimerRun, snapshot: TimerSnapshot): Int = when (run.setup.format) {
        TimerFormat.Amrap, TimerFormat.ForTime -> run.splits.size
        // Ended early: the round you were in doesn't count. Ran to the end: all of them.
        else -> if (run.finishedAt == null) {
            if (snapshot.phase == ClockPhase.Done) snapshot.rounds else (snapshot.round - 1).coerceAtLeast(0)
        } else {
            val total = run.setup.steps().sumOf { it.lengthMs ?: 0L }
            if (snapshot.workoutMs >= total) snapshot.rounds else (snapshot.round - 1).coerceAtLeast(0)
        }
    }

    /** Your slowest counted round (amrap, for time), or null with fewer than one. */
    fun slowestSplitMs(run: TimerRun): Long? =
        run.splits.mapIndexed { i, at -> at - (run.splits.getOrNull(i - 1) ?: 0L) }.maxOrNull()
}
