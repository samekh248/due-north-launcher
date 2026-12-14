package app.duenorth.launcher.core.designsystem

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.delay

/*
 * Ambient drift that only redraws when something actually moves.
 *
 * The glows, the ghost word and the now playing art drift very slowly: the
 * glows travel about 6 pixels a second. An infinite animation still asks for
 * a new frame 60 or 120 times a second, so almost every frame redraws the
 * same picture shifted by a tenth of a pixel, and re-blurs the glass on top.
 *
 *   infinite animation   ┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃  every frame
 *   stepped drift        ┃    ┃    ┃    ┃    ┃    ┃      only when it moves 1 px
 *
 * Instead, this works out how long the motion takes to cover one pixel at
 * its fastest, sleeps that long, then updates on the next frame. Between
 * steps nothing is drawn at all, so the GPU (and the screen, which can drop
 * its refresh rate) rests. A one-pixel step is too small to see, so the
 * drift looks exactly as smooth.
 *
 * Like any Compose animation it pauses when the launcher isn't visible
 * (screen off, or another app in front): frames stop, so does this.
 */

/**
 * Progress 0 → 1 → 0 over [periodMs] each way (like an infinite animation
 * with RepeatMode.Reverse), shaped by [easing], updated only often enough
 * that [travelPx] of movement advances about a pixel per step.
 *
 * Returns a constant 0 when [enabled] is false. Read `.value` in a draw or
 * graphicsLayer block so each step only redraws.
 */
@Composable
fun rememberAmbientDrift(
    enabled: Boolean,
    periodMs: Int,
    travelPx: Float,
    easing: Easing = LinearEasing,
): State<Float> = produceState(0f, enabled, periodMs, travelPx, easing) {
    value = 0f
    if (!enabled || periodMs <= 0) return@produceState
    val stepMs = ambientStepMs(periodMs, travelPx, maxSlope(easing))
    val start = withFrameMillis { it }
    while (true) {
        val now = withFrameMillis { it } // land each step on a real frame
        value = easing.transform(pingPong(now - start, periodMs))
        delay(stepMs)
    }
}

/** 0 → 1 over [periodMs], then back to 0 over the next [periodMs], forever. */
internal fun pingPong(elapsedMs: Long, periodMs: Int): Float {
    val cycle = (elapsedMs % (2L * periodMs)).toFloat() / periodMs // 0..2
    return if (cycle <= 1f) cycle else 2f - cycle
}

/**
 * Milliseconds between steps so the motion moves about [PIXELS_PER_STEP]
 * per step at its fastest point. [slope] is how much faster than linear the
 * easing gets at its steepest (1 for linear).
 *
 *   glow: ~115 px over 20 s, linear → a step every ~170 ms (6 a second)
 *
 * Never faster than a 60 Hz frame, never slower than [MAX_STEP_MS].
 */
internal fun ambientStepMs(periodMs: Int, travelPx: Float, slope: Float): Long {
    if (travelPx <= 0f) return MAX_STEP_MS
    val pxPerMs = travelPx * slope / periodMs
    return (PIXELS_PER_STEP / pxPerMs).toLong().coerceIn(MIN_STEP_MS, MAX_STEP_MS)
}

/** Steepest point of an easing curve, relative to linear (sampled; cheap and good enough). */
private fun maxSlope(easing: Easing): Float {
    if (easing === LinearEasing) return 1f
    var steepest = 1f
    var previous = easing.transform(0f)
    for (i in 1..SLOPE_SAMPLES) {
        val current = easing.transform(i / SLOPE_SAMPLES.toFloat())
        steepest = maxOf(steepest, (current - previous) * SLOPE_SAMPLES)
        previous = current
    }
    return steepest
}

private const val PIXELS_PER_STEP = 1f
private const val MIN_STEP_MS = 16L
private const val MAX_STEP_MS = 500L
private const val SLOPE_SAMPLES = 50
