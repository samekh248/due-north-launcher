package app.duenorth.launcher.data.timer

import kotlinx.serialization.Serializable

/*
 * The workout timer's formats, and the one idea they all share.
 *
 * Every format is a list of timed steps:
 *
 *   emom 12 × 1:00     ▕work 1:00▏work 1:00▏work 1:00▏ … 12 times
 *   tabata             ▕work 0:20▏rest 0:10▏work 0:20▏ … 8 rounds
 *   intervals 40/20 ×6 ▕work 0:40▏rest 0:20▏ …
 *   amrap 20:00        ▕work 20:00                        ▏ + a round counter
 *   for time, cap 15   ▕work, counting up, ends at 15:00  ▏
 *
 * So the clock (TimerClock) only has to know how to walk a list of steps,
 * and a new format is just a new way of building that list.
 *
 * Everything here is pure Kotlin (no Android), so it's unit-tested
 * (app/src/test/.../TimerPlanTest.kt).
 */

/** The styles of timing CrossFit-type workouts use. */
enum class TimerFormat(val label: String, val about: String) {
    ForTime("for time", "as fast as you can. counts up, with an optional time cap."),
    Amrap("amrap", "as many rounds as possible. tap +1 round as you go."),
    Emom("emom", "every minute on the minute. do the work, rest what's left."),
    Tabata("tabata", "8 rounds of 20 seconds work, 10 seconds rest."),
    Intervals("intervals", "your own work and rest, as many rounds as you like."),
}

/** Work or rest. Rest is drawn calmer: no accent glow. */
enum class StepKind { Work, Rest }

/**
 * One timed step. [lengthMs] null = open-ended (for time with no cap: it runs
 * until you tap done). [round] counts from 1.
 */
data class TimerStep(val kind: StepKind, val lengthMs: Long?, val round: Int)

/**
 * What you set up, for every format at once, so flicking between formats on
 * the setup screen never loses what you'd picked for each.
 *
 * Times are whole seconds. @Serializable: saved as JSON (TimerStore), so the
 * timer remembers your last setup and your recent ones.
 */
@Serializable
data class TimerSetup(
    val format: TimerFormat = TimerFormat.Emom,
    /** For time: the cap. 0 = no cap. */
    val capSec: Int = 15 * 60,
    /** Amrap: how long. */
    val amrapSec: Int = 20 * 60,
    /** Emom: every how long (1:00 is emom; 2:00 is "e2mom"). */
    val everySec: Int = 60,
    val emomRounds: Int = 12,
    /** Tabata: work and rest are fixed (20/10); only the rounds change. */
    val tabataRounds: Int = 8,
    /** Intervals. */
    val workSec: Int = 40,
    val restSec: Int = 20,
    val intervalRounds: Int = 6,
) {
    /** How many rounds the clock counts (1 for amrap and for time: those count rounds by your taps). */
    val rounds: Int
        get() = when (format) {
            TimerFormat.ForTime, TimerFormat.Amrap -> 1
            TimerFormat.Emom -> emomRounds
            TimerFormat.Tabata -> tabataRounds
            TimerFormat.Intervals -> intervalRounds
        }

    /** The steps, in order (see the drawing at the top of this file). */
    fun steps(): List<TimerStep> = when (format) {
        TimerFormat.ForTime -> listOf(TimerStep(StepKind.Work, capSec.takeIf { it > 0 }?.secondsToMs(), 1))
        TimerFormat.Amrap -> listOf(TimerStep(StepKind.Work, amrapSec.secondsToMs(), 1))
        TimerFormat.Emom -> (1..emomRounds).map { TimerStep(StepKind.Work, everySec.secondsToMs(), it) }
        TimerFormat.Tabata -> workRest(TABATA_WORK_SEC, TABATA_REST_SEC, tabataRounds)
        TimerFormat.Intervals -> workRest(workSec, restSec, intervalRounds)
    }

    /** Short words for this setup, as the widget and the recent list show them: "emom · 12 × 1:00". */
    fun summary(): String = when (format) {
        TimerFormat.ForTime -> if (capSec > 0) "for time · cap ${clock(capSec)}" else "for time · no cap"
        TimerFormat.Amrap -> "amrap · ${clock(amrapSec)}"
        TimerFormat.Emom -> "${emomName()} · $emomRounds × ${clock(everySec)}"
        TimerFormat.Tabata -> "tabata · $tabataRounds × ${clock(TABATA_WORK_SEC)} / ${clock(TABATA_REST_SEC)}"
        TimerFormat.Intervals -> "intervals · $intervalRounds × ${clock(workSec)} / ${clock(restSec)}"
    }

    /** The time the widget shows before you start: the whole workout, or the cap. */
    fun totalSec(): Int? = steps().let { steps ->
        if (steps.any { it.lengthMs == null }) null else (steps.sumOf { it.lengthMs ?: 0L } / 1000L).toInt()
    }

    /** "emom" for every 1:00, "e2mom" for every 2:00, and so on. Odd lengths stay "emom". */
    fun emomName(): String = if (everySec % 60 == 0 && everySec > 60) "e${everySec / 60}mom" else "emom"

    /** Keeps every number in a range the steppers allow (a hand-edited backup can't break the clock). */
    fun sanitized(): TimerSetup = copy(
        capSec = capSec.coerceIn(0, MAX_SEC),
        amrapSec = amrapSec.coerceIn(MIN_SEC, MAX_SEC),
        everySec = everySec.coerceIn(MIN_SEC, MAX_SEC),
        emomRounds = emomRounds.coerceIn(1, MAX_ROUNDS),
        tabataRounds = tabataRounds.coerceIn(1, MAX_ROUNDS),
        workSec = workSec.coerceIn(MIN_STEP_SEC, MAX_SEC),
        restSec = restSec.coerceIn(0, MAX_SEC),
        intervalRounds = intervalRounds.coerceIn(1, MAX_ROUNDS),
    )

    private fun workRest(work: Int, rest: Int, rounds: Int): List<TimerStep> = buildList {
        for (round in 1..rounds) {
            add(TimerStep(StepKind.Work, work.secondsToMs(), round))
            // No rest after the last round: the workout is over.
            if (rest > 0 && round < rounds) add(TimerStep(StepKind.Rest, rest.secondsToMs(), round))
        }
    }

    companion object {
        const val TABATA_WORK_SEC = 20
        const val TABATA_REST_SEC = 10
        const val MIN_SEC = 10
        const val MIN_STEP_SEC = 5
        const val MAX_SEC = 3 * 60 * 60
        const val MAX_ROUNDS = 99
    }
}

private fun Int.secondsToMs(): Long = this * 1000L

/** 75 → "1:15", 3600 → "1:00:00". */
fun clock(totalSec: Int): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "$h:${m.twoDigits()}:${s.twoDigits()}" else "$m:${s.twoDigits()}"
}

private fun Int.twoDigits(): String = toString().padStart(2, '0')

/**
 * How the − and + buttons step a time: small steps for short times, bigger
 * ones for long times, so you never tap forty times to reach 20:00.
 *
 *   under 1:00  → 5 s     under 5:00 → 15 s
 *   under 20:00 → 30 s    beyond     → 1:00
 */
fun timeStep(sec: Int, up: Boolean): Int {
    val probe = if (up) sec else sec - 1
    val step = when {
        probe < 60 -> 5
        probe < 5 * 60 -> 15
        probe < 20 * 60 -> 30
        else -> 60
    }
    return if (up) sec + step else sec - step
}
