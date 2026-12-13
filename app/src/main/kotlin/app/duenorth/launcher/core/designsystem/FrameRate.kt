package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.preferredFrameRate

/*
 * Frame-rate hints: same motion, fewer frames.
 *
 * A Pixel's screen can refresh 120 times a second, or drop to 60 (or lower)
 * to save power. Android picks the rate from what's on screen: anything that
 * keeps animating asks for frames, and by default it gets the fastest rate.
 *
 * Our ambient motion (the drifting glows, the ghost word's pan, the
 * scrolling text, the waveform) never stops while it's on screen, so without
 * a hint the phone would render 120 frames a second for as long as you look
 * at home. Each of those frames also re-blurs the glass well, which is the
 * most expensive thing we draw.
 *
 *   120 Hz  ┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃┃   GPU busy every 8 ms
 *    60 Hz  ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┃ ┃    half the work, same picture
 *
 * These animations move a pixel or two per frame at most, so 60 frames a
 * second looks the same to the eye. The hint is only a vote: the moment you
 * touch, scroll or swipe, Android boosts back to 120 for that gesture, and
 * transitions keep their full rate. So: slow, endless motion votes "normal";
 * everything you drive with your finger stays as fast as the screen allows.
 */

/**
 * Asks for the "normal" (≈ 60 Hz) frame rate while [active], for slow,
 * continuous ambient motion. Does nothing when [active] is false, so a still
 * screen doesn't vote at all.
 */
fun Modifier.ambientFrameRate(active: Boolean): Modifier =
    if (active) this.preferredFrameRate(DueNorthMotion.AmbientFrameRate) else this
