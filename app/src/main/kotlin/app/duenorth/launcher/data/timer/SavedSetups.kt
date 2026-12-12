package app.duenorth.launcher.data.timer

/*
 * Saved workouts (timer setup › saved). Plain list helpers, kept apart from
 * WorkoutTimer so they can be unit tested without Android.
 *
 * Two setups count as the same workout when they read the same ("amrap · 20:00"):
 * a saved emom doesn't remember the amrap length you happened to have set.
 */

/** How many saved workouts we keep. Saving one more drops the oldest. */
const val SAVED_COUNT = 12

/** True if [setup] is already one of these saved workouts. */
fun List<TimerSetup>.hasSaved(setup: TimerSetup): Boolean = any { it.summary() == setup.summary() }

/** [setup] first (moved up if it was already saved), at most [SAVED_COUNT]. */
fun List<TimerSetup>.withSaved(setup: TimerSetup): List<TimerSetup> =
    (listOf(setup) + filterNot { it.summary() == setup.summary() }).take(SAVED_COUNT)

/** Everything except [setup]. */
fun List<TimerSetup>.withoutSaved(setup: TimerSetup): List<TimerSetup> = filterNot { it.summary() == setup.summary() }
