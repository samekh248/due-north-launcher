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
    const val CROSSFADE_MS = 220
    const val FADE_OUT_MS = 150
    const val THEME_CHANGE_MS = 400
    const val GLOW_DRIFT_MS = 20_000

    /** Rows rise in when a screen opens (mockup: `.in` 450 ms, 28px). */
    const val ROW_RISE_MS = 450
    /** Delay between one row and the next, so a list "pours" in, Metro style. */
    const val ROW_STAGGER_MS = 30
    /** Rows after this index don't wait any longer (keeps long lists snappy). */
    const val ROW_STAGGER_MAX_INDEX = 9
    val RiseDistance = 28.dp

    /**
     * How far the accent glow slides at full tilt (tilt parallax). The violet
     * glow slides half as far the OTHER way, so the two visibly part and
     * cross: that relative motion is what reads as depth through the blur.
     */
    val TiltShift = 44.dp

    /** Opacity of a pressed row. */
    const val PRESSED_ALPHA = 0.55f

    /** Title slides left this much per section (spec: −60dp per section, 550 ms). */
    val ParallaxStep = 60.dp
}

/**
 * What motion is allowed right now. Derived from the in-app settings AND the
 * system ("Remove animations" in Android accessibility, and battery saver).
 */
@Immutable
data class MotionPolicy(
    /** Slides, parallax, rotations and staggered rows. Off → cross-fades only. */
    val fullMotion: Boolean,
    /** Continuous background drift. Also off in battery saver or with glow drift off. */
    val ambientMotion: Boolean,
)
