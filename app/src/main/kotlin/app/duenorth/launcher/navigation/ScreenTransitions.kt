package app.duenorth.launcher.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import app.duenorth.launcher.core.designsystem.DueNorthMotion

/*
 * How one screen hands over to the next. NavDisplay (DueNorthApp.kt) picks
 * one of these for every push, pop and predictive-back gesture.
 *
 *   tap a row / the arrow     screenTransition: rise from below, sink away
 *   swipe home ⇄ all apps     panTransition:    pan sideways, like a panorama
 *   reduce motion             both become a plain cross-fade
 */

/**
 * Every built-in screen comes up from the bottom and goes away downward,
 * so it appears and disappears where your thumb comes from:
 *
 *   opening  ▲  new screen slides up 1/14 of the height and fades in
 *   closing  ▼  old screen sinks down and fades out, quicker
 *
 * Its rows then finish rising in one by one (see Entrance.kt).
 * The same spec runs for back and for the predictive back gesture, where
 * your finger drives it. With reduce motion it is a plain cross-fade.
 */
internal fun screenTransition(fullMotion: Boolean): ContentTransform {
    if (!fullMotion) {
        return fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS))
    }
    val enter = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) +
        slideInVertically(tween(DueNorthMotion.SCREEN_ENTER_MS, easing = DueNorthMotion.EaseOutExpo)) { height ->
            (height * DueNorthMotion.SCREEN_SLIDE_FRACTION).toInt() // starts below (positive y is down)
        }
    val exit = fadeOut(tween(DueNorthMotion.SCREEN_EXIT_MS)) +
        slideOutVertically(tween(DueNorthMotion.SCREEN_EXIT_MS)) { height ->
            (height * DueNorthMotion.SCREEN_SLIDE_FRACTION).toInt() // sinks down
        }
    return enter togetherWith exit
}

/**
 * When a swipe moves you, the screens pan sideways, like one long panorama
 * with all apps and settings off to the right of home (where the arrow points).
 *
 *   forward  ◀  home carries on out to the left (from wherever your finger
 *               left it), all apps glides in from the right
 *   back     ▶  the same in reverse: home glides in from the left
 *
 * With reduce motion it is a plain cross-fade.
 */
internal fun panTransition(fullMotion: Boolean, forward: Boolean): ContentTransform {
    if (!fullMotion) {
        return fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS))
    }
    // +1: the new screen comes from the right. Slide offsets are screen
    // pixels, so this holds in the mirrored right-hand layout too.
    val from = if (forward) 1 else -1
    val enter = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) +
        slideInHorizontally(tween(DueNorthMotion.SCREEN_ENTER_MS, easing = DueNorthMotion.EaseOutExpo)) { width ->
            (width * DueNorthMotion.PAN_SLIDE_FRACTION).toInt() * from
        }
    val exit = fadeOut(tween(DueNorthMotion.SCREEN_EXIT_MS)) +
        slideOutHorizontally(tween(DueNorthMotion.SCREEN_EXIT_MS)) { width ->
            -(width * DueNorthMotion.PAN_SLIDE_FRACTION).toInt() * from
        }
    return enter togetherWith exit
}
