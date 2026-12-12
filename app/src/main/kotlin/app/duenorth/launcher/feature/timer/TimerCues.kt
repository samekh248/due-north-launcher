package app.duenorth.launcher.feature.timer

import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.duenorth.launcher.core.designsystem.TimerMotion
import app.duenorth.launcher.data.timer.TimerSnapshot

/**
 * Beeps and buzzes while the full-screen clock is open:
 *
 *   last 3 seconds of a step   short beep + a light tick you feel
 *   a new step (go, rest, …)   long beep  + a firmer buzz
 *   done                       long beep  + a firmer buzz
 *
 * No permissions: ToneGenerator plays the phone's own built-in tones (nothing
 * to download or bundle, so it works offline), and the buzz goes through the
 * screen's haptic feedback, which apps may use without asking. Android only
 * buzzes if touch feedback is on in the phone's settings.
 *
 * It also keeps the screen on while the clock is showing, so you can glance
 * at it mid-set without touching the phone.
 */
@Composable
internal fun TimerCues(snapshot: TimerSnapshot?, sounds: Boolean, buzz: Boolean) {
    val view = LocalView.current

    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // STREAM_MUSIC: the beeps follow the media volume and play over your music.
    // runCatching: a phone with no free audio channel just stays quiet, instead of crashing.
    val tones = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, TimerMotion.BEEP_VOLUME) }.getOrNull() }
    DisposableEffect(tones) { onDispose { tones?.release() } }

    // What we last saw (step, second), so each cue plays once, on the change.
    var last by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(snapshot?.stepIndex, snapshot?.shownSec, snapshot?.paused) {
        val now = snapshot ?: return@LaunchedEffect
        val seen = now.stepIndex to now.shownSec
        val before = last
        last = seen
        // The first frame (opening the clock mid-workout) and paused frames make no sound.
        if (before == null || now.paused || before == seen) return@LaunchedEffect
        when {
            before.first != now.stepIndex -> {
                if (sounds) tones?.startTone(ToneGenerator.TONE_CDMA_HIGH_L, TimerMotion.LONG_BEEP_MS)
                if (buzz) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            }
            !now.countsUp && now.shownSec in 1..COUNTDOWN_SECONDS -> {
                if (sounds) tones?.startTone(ToneGenerator.TONE_PROP_BEEP, TimerMotion.SHORT_BEEP_MS)
                if (buzz) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }
}

/** Beeps for the last this-many seconds of each step. */
internal const val COUNTDOWN_SECONDS = 3

/**
 * While the clock is showing, the status bar and navigation bar slide out
 * of the way, so the clock has the whole screen. Swipe in from an edge to
 * see them for a moment. They come back as soon as the clock closes.
 */
@Composable
internal fun FullScreenWhileShown() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
