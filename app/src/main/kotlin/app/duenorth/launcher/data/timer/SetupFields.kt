package app.duenorth.launcher.data.timer

/*
 * The numbers each format asks for on the setup screen (canvas board 20, idea a).
 *
 *   emom       every 1:00 · rounds 12
 *   amrap      time 20:00
 *   for time   time cap 15:00 (or none)
 *   tabata     rounds 8            (20 s on / 10 s off is fixed)
 *   intervals  work 0:40 · rest 0:20 · rounds 6
 *
 * Each field knows how to read itself from a TimerSetup, step up or down (one
 * notch of a drag), jump to a preset, and describe itself. The screen just lays
 * them out, so adding a format means adding its fields here.
 */
enum class SetupField(val label: String, val isTime: Boolean) {
    Cap("time cap", isTime = true),
    AmrapTime("time", isTime = true),
    Every("every", isTime = true),
    EmomRounds("rounds", isTime = false),
    TabataRounds("rounds", isTime = false),
    Work("work", isTime = true),
    Rest("rest", isTime = true),
    IntervalRounds("rounds", isTime = false),
    ;

    /** The number as stored: seconds for times, a count for rounds. 0 means "none" for cap and rest. */
    fun valueOf(setup: TimerSetup): Int = when (this) {
        Cap -> setup.capSec
        AmrapTime -> setup.amrapSec
        Every -> setup.everySec
        EmomRounds -> setup.emomRounds
        TabataRounds -> setup.tabataRounds
        Work -> setup.workSec
        Rest -> setup.restSec
        IntervalRounds -> setup.intervalRounds
    }

    /** [setup] with this field set to [value], kept in range. */
    fun set(setup: TimerSetup, value: Int): TimerSetup = when (this) {
        Cap -> setup.copy(capSec = value)
        AmrapTime -> setup.copy(amrapSec = value)
        Every -> setup.copy(everySec = value)
        EmomRounds -> setup.copy(emomRounds = value)
        TabataRounds -> setup.copy(tabataRounds = value)
        Work -> setup.copy(workSec = value)
        Rest -> setup.copy(restSec = value)
        IntervalRounds -> setup.copy(intervalRounds = value)
    }.sanitized()

    /** What the big number shows: "15:00", "none", "12". */
    fun display(setup: TimerSetup): String {
        val value = valueOf(setup)
        return when {
            canBeNone && value == 0 -> "none"
            isTime -> clock(value)
            else -> value.toString()
        }
    }

    /** One notch up or down. Times step by 5 s, 15 s, 30 s or a minute depending on size (timeStep). */
    fun step(setup: TimerSetup, up: Boolean): TimerSetup {
        val value = valueOf(setup)
        val next = when {
            !isTime -> value + if (up) 1 else -1
            // Cap and rest go down to "none" (0) instead of stopping at their minimum.
            canBeNone && value == 0 -> if (up) firstAfterNone else 0
            canBeNone && !up && value <= firstAfterNone -> 0
            else -> timeStep(value, up)
        }
        return set(setup, next)
    }

    /** One-tap values under the number. 0 is "none" for cap and rest. */
    val presets: List<Int>
        get() = when (this) {
            Cap -> listOf(0, 10 * 60, 12 * 60, 15 * 60, 20 * 60)
            AmrapTime -> listOf(7 * 60, 10 * 60, 12 * 60, 15 * 60, 20 * 60)
            Every -> listOf(30, 60, 90, 120, 180)
            EmomRounds -> listOf(5, 8, 10, 12, 15, 20)
            TabataRounds -> listOf(4, 6, 8, 10)
            Work -> listOf(20, 30, 40, 45, 60)
            Rest -> listOf(0, 10, 15, 20, 30)
            IntervalRounds -> listOf(4, 6, 8, 10, 12)
        }

    /** A preset as its chip reads: "none", "1:30", "12". */
    fun presetLabel(value: Int): String = when {
        canBeNone && value == 0 -> "none"
        isTime -> clock(value)
        else -> value.toString()
    }

    private val canBeNone: Boolean get() = this == Cap || this == Rest

    /** Stepping up from "none" lands here. */
    private val firstAfterNone: Int get() = if (this == Cap) 60 else 5
}

/** The fields this format asks for, most important first (the first one is drawn biggest). */
fun TimerFormat.fields(): List<SetupField> = when (this) {
    TimerFormat.ForTime -> listOf(SetupField.Cap)
    TimerFormat.Amrap -> listOf(SetupField.AmrapTime)
    TimerFormat.Emom -> listOf(SetupField.Every, SetupField.EmomRounds)
    TimerFormat.Tabata -> listOf(SetupField.TabataRounds)
    TimerFormat.Intervals -> listOf(SetupField.Work, SetupField.Rest, SetupField.IntervalRounds)
}
