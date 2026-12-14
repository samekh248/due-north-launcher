package app.duenorth.launcher.core.designsystem

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.abs

/*
 * Tilt parallax: as you tilt the phone, the glows behind the glass shift a
 * little the other way, so the glass seems to float above them.
 *
 *    tilt right ↻          glows drift left ←
 *   ┌─────────┐          ┌─────────┐
 *   │ ░glass░ │   ──▶    │ ░glass░ │   (the glass and text never move)
 *   │  ●   ●  │          │●   ●    │
 *   └─────────┘          └─────────┘
 *
 * How: the gravity sensor says which way "down" is, as a 3D vector. We
 * compare it with a slowly-following "resting" direction, so only *changes*
 * in tilt move the glows. Hold the phone at a new angle and the glows ease
 * back to centre over a few seconds, so lying in bed or standing up both
 * rest at the middle.
 *
 * Cost: one sensor at ~50 Hz, only while the launcher is in front
 * and full motion is allowed. Redraws only when the tilt changes by a
 * visible amount (TILT_STEP), so a phone lying still draws nothing new.
 * Off with reduce motion, battery saver, and
 * settings › look › glow drift. Motion sensors need no permission.
 */

/** How far (in units of g) a tilt must change to reach full offset. ~12°. */
private const val FULL_TILT = 0.2f

/** Seconds for the resting direction to catch up with how you hold the phone. Longer = the glows stay shifted longer. */
private const val REST_SECONDS = 4f

/**
 * Smallest change in tilt worth a redraw, in the −1..1 units of the output:
 * 0.4% of the full shift: about half a pixel at our 44 dp TiltShift.
 */
private const val TILT_STEP = 0.004f

/** Seconds of smoothing on the output, so sensor jitter never shows but the glows still feel attached. */
private const val SMOOTH_SECONDS = 0.06f

/** Exponential follow factor for a step of [dtSeconds] (same feel at any sensor rate). */
private fun follow(dtSeconds: Float, timeConstant: Float): Float = 1f - kotlin.math.exp(-dtSeconds / timeConstant)

/**
 * Current tilt as an Offset in −1..1 on each axis (x: left/right, y: towards/away).
 * Read `.value` inside a draw block so changes only redraw, never recompose.
 */
@Composable
fun rememberTilt(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = enabled && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    DisposableEffect(active) {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val gravity = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        if (!active || gravity == null) {
            tilt.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val listener = object : SensorEventListener {
            private var restX = Float.NaN
            private var restY = 0f
            private var outX = 0f
            private var outY = 0f
            private var lastNanos = 0L

            override fun onSensorChanged(event: SensorEvent) {
                // Normalise to units of g: x = left/right, y = top/bottom of the phone.
                val gx = event.values[0] / SensorManager.GRAVITY_EARTH
                val gy = event.values[1] / SensorManager.GRAVITY_EARTH
                if (restX.isNaN()) { restX = gx; restY = gy; lastNanos = event.timestamp }
                // Seconds since the last reading (event timestamps are in nanoseconds).
                val dt = ((event.timestamp - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNanos = event.timestamp
                val rest = follow(dt, REST_SECONDS)
                restX += (gx - restX) * rest
                restY += (gy - restY) * rest
                val targetX = ((gx - restX) / FULL_TILT).coerceIn(-1f, 1f)
                val targetY = ((gy - restY) / FULL_TILT).coerceIn(-1f, 1f)
                val smooth = follow(dt, SMOOTH_SECONDS)
                outX += (targetX - outX) * smooth
                outY += (targetY - outY) * smooth
                // Only pass it on when it moved enough to see. A phone lying
                // still still sends tiny jitter 50 times a second; without
                // this, every one of those would redraw (and re-blur) the glows.
                val shown = tilt.value
                if (abs(outX - shown.x) >= TILT_STEP || abs(outY - shown.y) >= TILT_STEP) {
                    tilt.value = Offset(outX, outY)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME) // ~50 Hz: smooth enough to feel attached
        onDispose {
            sensorManager.unregisterListener(listener)
            tilt.value = Offset.Zero
        }
    }
    return tilt
}
