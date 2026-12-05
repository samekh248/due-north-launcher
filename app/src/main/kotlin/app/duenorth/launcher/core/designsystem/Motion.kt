package app.duenorth.launcher.core.designsystem

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/** Motion tokens from the spec ("Motion" section). One place to tune the feel. */
object DueNorthMotion {
    /** CSS `cubic-bezier(.22,1,.36,1)`, a.k.a. ease-out-expo: fast start, long soft landing. */
    val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    const val ARROW_ROTATE_MS = 450
    const val ROW_PRESS_MS = 150
    const val PARALLAX_MS = 550
    const val SCREEN_CHANGE_MS = 450
    const val CROSSFADE_MS = 220
    const val GLOW_DRIFT_MS = 20_000

    /** Opacity of a pressed row. */
    const val PRESSED_ALPHA = 0.55f

    /** Title slides left this much per level of depth (home 0, settings 1, category 2). */
    val ParallaxStep = 60.dp
}

/**
 * What motion is allowed right now. Derived from the in-app setting AND the
 * system ("Remove animations" in Android accessibility, and battery saver).
 */
@Immutable
data class MotionPolicy(
    /** Slides, parallax and rotations. Off → cross-fades only. */
    val fullMotion: Boolean,
    /** Continuous background drift. Also off in battery saver. */
    val ambientMotion: Boolean,
)
