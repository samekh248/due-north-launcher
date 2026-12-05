package app.duenorth.launcher.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/*
 * The "rise in" animation every list uses when its screen opens:
 *
 *   row 0  ░░▓▓██           each row slides 28dp in from the side and fades up,
 *   row 1    ░░▓▓██         30 ms after the row above it, with ease-out-expo.
 *   row 2      ░░▓▓██       Going back, rows come in from the left instead.
 *
 * Implementation: ONE Animatable per screen runs 0 → 1, and every row works
 * out its own progress from it inside `graphicsLayer { }`. Reading animated
 * values inside graphicsLayer only re-draws, it never re-composes, so this
 * costs almost nothing even with a long list.
 *
 * With reduce motion, rows just fade in together (spec: cross-fades only).
 */

/** Which way the user last moved. Set by DueNorthApp from the Navigator. */
enum class NavDirection { Forward, Back }

val LocalNavDirection = staticCompositionLocalOf { NavDirection.Forward }

@Stable
class Entrance internal constructor(
    internal val progress: Animatable<Float, AnimationVector1D>,
    internal val fromRight: Boolean,
    internal val fullMotion: Boolean,
) {
    internal val totalMs: Int =
        if (fullMotion) {
            DueNorthMotion.ROW_RISE_MS + DueNorthMotion.ROW_STAGGER_MS * DueNorthMotion.ROW_STAGGER_MAX_INDEX
        } else {
            DueNorthMotion.CROSSFADE_MS
        }
}

/** Creates the screen's entrance and starts it. Call once per screen. */
@Composable
fun rememberEntrance(): Entrance {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val direction = LocalNavDirection.current
    val entrance = remember {
        Entrance(Animatable(0f), fromRight = direction == NavDirection.Forward, fullMotion = fullMotion)
    }
    LaunchedEffect(entrance) {
        entrance.progress.animateTo(1f, tween(entrance.totalMs, easing = LinearEasing))
    }
    return entrance
}

/** Makes this row the [index]th to rise in as [entrance] plays. */
fun Modifier.entrance(entrance: Entrance, index: Int): Modifier = graphicsLayer {
    val elapsedMs = entrance.progress.value * entrance.totalMs
    if (!entrance.fullMotion) {
        alpha = entrance.progress.value
        return@graphicsLayer
    }
    val startMs = DueNorthMotion.ROW_STAGGER_MS * index.coerceAtMost(DueNorthMotion.ROW_STAGGER_MAX_INDEX)
    val linear = ((elapsedMs - startMs) / DueNorthMotion.ROW_RISE_MS).coerceIn(0f, 1f)
    val eased = DueNorthMotion.EaseOutExpo.transform(linear)
    val side = if (entrance.fromRight) 1f else -1f
    alpha = eased
    translationX = (1f - eased) * DueNorthMotion.RiseDistance.toPx() * side
}
