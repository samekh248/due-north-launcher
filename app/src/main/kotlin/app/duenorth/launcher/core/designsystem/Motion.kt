package app.duenorth.launcher.core.designsystem

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.unit.dp

/** Motion tokens from the spec ("Motion" section). One place to tune the feel. */
object DueNorthMotion {
    /** CSS `cubic-bezier(.22,1,.36,1)`, a.k.a. ease-out-expo: fast start, long soft landing. */
    val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    const val ARROW_ROTATE_MS = 450
    const val ROW_PRESS_MS = 150
    const val PARALLAX_MS = 550
    const val CROSSFADE_MS = 160
    /** A toggle's thumb sliding across, and its track filling with the accent. */
    const val SWITCH_MS = 220
    /** A locked toggle ("always") is drawn at this opacity: on, but not yours to change. */
    const val LOCKED_SWITCH_ALPHA = 0.5f
    const val FADE_OUT_MS = 110
    const val THEME_CHANGE_MS = 400
    const val GLOW_DRIFT_MS = 20_000
    /**
     * Frame rate for endless ambient motion (glow drift, ghost word pan,
     * scrolling text, waveform). "Normal" is about 60 Hz: half a 120 Hz
     * screen's work, and these move too slowly for the difference to show.
     * See FrameRate.kt.
     */
    val AmbientFrameRate = FrameRateCategory.Normal

    /**
     * Rows rise up into place when a screen opens. Quicker than the mockup's
     * 450 ms after trying it on the phone: navigation should feel instant.
     */
    const val ROW_RISE_MS = 260
    /** Delay between one row and the next, so a list "pours" up into place. */
    const val ROW_STAGGER_MS = 16
    /** Rows after this index don't wait any longer (keeps long lists snappy). */
    const val ROW_STAGGER_MAX_INDEX = 9
    val RiseDistance = 28.dp

    /**
     * Matrix text (Decode.kt): home's words show as alien symbols for HOLD_MS, then
     * their letters lock in over SETTLE_MS. Each row runs a beat (ROW_STAGGER_MS) after
     * the one above. The hold is long enough to see once a closing app is out of the way.
     */
    const val DECODE_HOLD_MS = 240
    const val DECODE_SETTLE_MS = 420
    const val DECODE_ROW_STAGGER_MS = 30
    /** How often a symbol changes to another. */
    const val DECODE_FLICKER_MS = 60
    /** Symbols are a bit smaller and fainter than the letters, so each letter "lands" as it turns real. */
    const val DECODE_GLYPH_SCALE = 0.8f
    const val DECODE_GLYPH_ALPHA = 0.7f

    /**
     * Screens slide up from below as they open, and sink down as they close,
     * so they come and go from where your thumb is. The distance is a
     * fraction of the screen's height (1/14 ≈ 60dp on a phone).
     */
    const val SCREEN_ENTER_MS = 240
    const val SCREEN_EXIT_MS = 140
    const val SCREEN_SLIDE_FRACTION = 1f / 14f

    /**
     * The faint watermark word slides in quickly from the screen edge it
     * hangs off (the left, or the right in right-handed mode), and slips
     * back out that way as it changes.
     */
    const val GHOST_ENTER_MS = 220
    const val GHOST_EXIT_MS = 120
    val GhostSlide = 96.dp

    /**
     * Your scrolling text glides across home at this steady speed, in dp per
     * second: brisk enough to feel alive, still easy to read. It loops like a
     * ribbon, the start following the end one gap behind (DueNorthLayout.MarqueeGap).
     */
    const val MARQUEE_DP_PER_SECOND = 50f

    /**
     * How far the accent glow slides at full tilt (tilt parallax). The violet
     * glow slides half as far the OTHER way, so the two visibly part and
     * cross: that relative motion is what reads as depth through the blur.
     */
    val TiltShift = 44.dp

    /**
     * Switching thumbs (double-tap beside the arrow on home, or picking the
     * other hand in settings):
     *
     *   the arrow   glides along the bottom to the other corner (ARROW_MS)
     *   the rows    slip a little toward the new side and fade (OUT_MS),
     *               jump to the other edge while invisible, then glide the
     *               rest of the way in and fade up (IN_MS)
     *
     * Both keep moving the same way, so it reads as one sweep across the
     * screen. With reduce motion it's a plain cross-fade.
     */
    const val HAND_FLIP_ARROW_MS = 420
    const val HAND_FLIP_OUT_MS = 110
    const val HAND_FLIP_IN_MS = 280
    val HandFlipShift = 40.dp

    /**
     * Swipe left on home for all apps, right on all apps or settings for
     * home (SwipeToNavigate.kt). Let go past
     * this distance, or flick faster than this speed, and it opens; the rows
     * fade toward MIN_ALPHA as you near the line. Then the screens pan
     * sideways by this fraction of the width.
     */
    val SwipeOpenDistance = 96.dp
    val SwipeOpenVelocity = 900.dp // per second
    const val SWIPE_OPEN_MIN_ALPHA = 0.45f
    const val PAN_SLIDE_FRACTION = 0.25f

    /** Opacity of home's other rows while the messages row is unfolded. */
    const val STEPPED_BACK_ALPHA = 0.35f

    /**
     * Reveal light (concept B): it comes up almost at once under your finger,
     * then lingers and fades slowly after you let go, like Fluent's Reveal.
     */
    const val REVEAL_IN_MS = 90
    const val REVEAL_OUT_MS = 600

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
