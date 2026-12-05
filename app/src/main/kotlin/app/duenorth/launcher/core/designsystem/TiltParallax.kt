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
 * back to centre within a couple of seconds, so lying in bed or standing
 * up both rest at the middle.
 *
 * Cost: one sensor at UI rate (~60 Hz), only while the launcher is in front
 * and full motion is allowed. Off with reduce motion, battery saver, and
 * settings › look › glow drift. Motion sensors need no permission.
 */

/** How far (in units of g) a tilt must change to reach full offset. ~15°. */
private const val FULL_TILT = 0.26f

/** How quickly the resting direction catches up (per sensor event). Smaller = slower re-centring. */
private const val REST_FOLLOW = 0.012f

/** Smoothing for the output, so sensor jitter never shows. */
private const val SMOOTHING = 0.15f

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

            override fun onSensorChanged(event: SensorEvent) {
                // Normalise to units of g: x = left/right, y = top/bottom of the phone.
                val gx = event.values[0] / SensorManager.GRAVITY_EARTH
                val gy = event.values[1] / SensorManager.GRAVITY_EARTH
                if (restX.isNaN()) { restX = gx; restY = gy }
                restX += (gx - restX) * REST_FOLLOW
                restY += (gy - restY) * REST_FOLLOW
                val targetX = ((gx - restX) / FULL_TILT).coerceIn(-1f, 1f)
                val targetY = ((gy - restY) / FULL_TILT).coerceIn(-1f, 1f)
                outX += (targetX - outX) * SMOOTHING
                outY += (targetY - outY) * SMOOTHING
                tilt.value = Offset(outX, outY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_UI)
        onDispose {
            sensorManager.unregisterListener(listener)
            tilt.value = Offset.Zero
        }
    }
    return tilt
}
