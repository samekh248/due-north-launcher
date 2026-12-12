package app.duenorth.launcher.data.timer

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * The workout timer, shared by home's widget and the full-screen clock.
 *
 *   home widget ──tap──▶ setup ──start──▶ clock ──×──▶ home (still running)
 *        ▲                                  │
 *        └────────── tap while running ─────┘
 *
 * One instance lives in AppContainer, so the widget and the clock always
 * show the same timer. Every change is written to its own small DataStore
 * file ("timer"), so a running timer, your last setup and your recent ones
 * survive Android closing the app in the background.
 *
 * No new permissions: the timer beeps and buzzes only while the clock is on
 * screen (and keeps the screen on while it is). Leave it and it keeps
 * time exactly (see TimerClock), it just stays quiet.
 */

/** Which timer screen is over home, if any. */
enum class TimerScreen { Closed, Setup, Clock }

/** The timer's own settings, and what it remembers. */
@Serializable
data class TimerPrefs(
    val setup: TimerSetup = TimerSetup(),
    /** Short beeps for the last 3 seconds, a long one at each new step. */
    val sounds: Boolean = true,
    /** A short buzz with each beep. */
    val buzz: Boolean = true,
    val leadInSec: Int = 10,
    /** The last few setups you started, newest first. */
    val recent: List<TimerSetup> = emptyList(),
    /** Workouts you saved on the setup screen, newest first. */
    val saved: List<TimerSetup> = emptyList(),
    /** The timer that's running (or finished and not yet closed). */
    val run: TimerRun? = null,
)

private val Context.timerDataStore: DataStore<Preferences> by preferencesDataStore(name = "timer")

class WorkoutTimer(context: Context, private val scope: CoroutineScope) {
    private val store = context.applicationContext.timerDataStore

    private val _prefs = MutableStateFlow(TimerPrefs())
    /** Settings, last setup, recent setups and the running timer. Updates instantly; saved in the background. */
    val prefs: StateFlow<TimerPrefs> = _prefs.asStateFlow()

    private val _screen = MutableStateFlow(TimerScreen.Closed)
    val screen: StateFlow<TimerScreen> = _screen.asStateFlow()

    init {
        // Load what was saved. Until then the defaults show (a fraction of a second at most).
        scope.launch {
            val saved = store.data.first()[KEY]?.let { json -> runCatching { JSON.decodeFromString(TimerPrefs.serializer(), json) }.getOrNull() }
            if (saved != null) {
                _prefs.update { current ->
                    // If you changed something in that first instant, keep it.
                    if (current == TimerPrefs()) saved.sanitized() else current
                }
            }
        }
    }

    /** Home's widget: open the clock if a timer is going, else setup. */
    fun openFromHome() {
        _screen.value = if (_prefs.value.run != null) TimerScreen.Clock else TimerScreen.Setup
    }

    fun openSetup() { _screen.value = TimerScreen.Setup }

    /** Closes whatever is showing. A running timer keeps running (home's widget shows it). */
    fun close() { _screen.value = TimerScreen.Closed }

    fun changeSetup(transform: (TimerSetup) -> TimerSetup) = edit { it.copy(setup = transform(it.setup).sanitized()) }

    fun setSounds(on: Boolean) = edit { it.copy(sounds = on) }
    fun setBuzz(on: Boolean) = edit { it.copy(buzz = on) }
    fun setLeadIn(sec: Int) = edit { it.copy(leadInSec = sec) }

    /** Setup › save this: keeps the setup on screen in your saved workouts. */
    fun saveSetup() = edit { it.copy(saved = it.saved.withSaved(it.setup)) }

    /** Press and hold a saved workout › remove. */
    fun removeSaved(setup: TimerSetup) = edit { it.copy(saved = it.saved.withoutSaved(setup)) }

    /** Starts the setup on screen, remembers it as recent, and shows the clock. */
    fun start() {
        val now = SystemClock.elapsedRealtime()
        edit { p ->
            p.copy(
                run = TimerRun(p.setup, leadInMs = p.leadInSec * 1000L, startedAt = now),
                recent = (listOf(p.setup) + p.recent.filter { it.summary() != p.setup.summary() }).take(RECENT_COUNT),
            )
        }
        _screen.value = TimerScreen.Clock
    }

    fun pause() = editRun { it.pause(SystemClock.elapsedRealtime()) }
    fun resume() = editRun { it.resume(SystemClock.elapsedRealtime()) }
    fun finish() = editRun { it.finish(SystemClock.elapsedRealtime()) }
    fun addRound() = editRun { it.addRound(SystemClock.elapsedRealtime()) }
    fun undoRound() = editRun { it.undoRound() }
    fun skipLeadIn() = editRun { it.skipLeadIn(SystemClock.elapsedRealtime()) }

    /** Done screen › again: back to setup with the same timer ready. */
    fun again() {
        edit { it.copy(run = null) }
        _screen.value = TimerScreen.Setup
    }

    /** Done screen › close: the timer is put away and the widget shows your setup again. */
    fun dismiss() {
        edit { it.copy(run = null) }
        _screen.value = TimerScreen.Closed
    }

    private fun editRun(transform: (TimerRun) -> TimerRun) = edit { p -> p.copy(run = p.run?.let(transform)) }

    // Optimistic: the screen changes now, the disk catches up a moment later.
    // One write at a time, always of the newest state, so a slow write can't land after a newer one.
    private val writing = Mutex()
    private fun edit(transform: (TimerPrefs) -> TimerPrefs) {
        _prefs.updateAndGet(transform)
        scope.launch {
            writing.withLock {
                val latest = JSON.encodeToString(TimerPrefs.serializer(), _prefs.value)
                store.edit { it[KEY] = latest }
            }
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("timer")
        const val RECENT_COUNT = 3
        val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    }
}

/** Every saved number back in range (a timer saved by a newer version, or a hand-edited file). */
private fun TimerPrefs.sanitized(): TimerPrefs = copy(
    setup = setup.sanitized(),
    leadInSec = leadInSec.coerceIn(0, 30),
    recent = recent.map { it.sanitized() },
    saved = saved.map { it.sanitized() }.take(SAVED_COUNT),
    // A run from before the phone restarted can't be resumed: elapsedRealtime starts again from 0.
    run = run?.takeIf { it.startedAt <= SystemClock.elapsedRealtime() }?.let { it.copy(setup = it.setup.sanitized()) },
)
