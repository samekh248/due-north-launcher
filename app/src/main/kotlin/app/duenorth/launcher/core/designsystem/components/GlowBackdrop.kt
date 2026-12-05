package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.rememberTilt

/**
 * Two soft coloured glows (accent + violet) behind the glass, slowly drifting
 * on a 20 s loop (spec "Background glows" + "Motion").
 *
 * Performance note: each glow is a radial gradient that fades to transparent,
 * which *looks* like a heavily blurred circle but costs nothing to draw: no
 * real blur pass, so it's cheap even while animating. Drift stops entirely
 * with reduce motion, battery saver, or settings › look › glow drift off.
 *
 * The shell marks this layer as the Haze "source": it's what the frosted
 * glass well blurs. (The text on the glass is never blurred.)
 */
@Composable
fun GlowBackdrop(modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    val drift: State<Float> = if (DueNorthTheme.motion.ambientMotion) {
        rememberInfiniteTransition(label = "glowDrift").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(DueNorthMotion.GLOW_DRIFT_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse, // "alternate" in CSS terms
            ),
            label = "drift",
        )
    } else {
        remember { StaticHalf }
    }

    // Tilt parallax shares the ambient-motion switch with drift.
    val tilt = rememberTilt(enabled = DueNorthTheme.motion.ambientMotion && colors.glowAccent.alpha > 0f)

    Canvas(modifier) {
        val t = drift.value // read inside the draw block → only redraws, never recomposes
        // Glows slide towards the "downhill" side. The violet one moves less, so they part a little: depth.
        val shift = Offset(tilt.value.x, tilt.value.y) * DueNorthMotion.TiltShift.toPx()
        val radius = size.minDimension * 0.75f
        // Positions follow the mockup: accent glow top-right, violet glow bottom-left.
        drawGlow(colors.glowAccent, Offset(size.width * (0.82f - 0.09f * t), size.height * (0.32f + 0.03f * t)) + shift, radius)
        drawGlow(colors.glowViolet, Offset(size.width * (0.10f + 0.06f * t), size.height * (0.73f - 0.03f * t)) + shift * 0.6f, radius * 0.9f)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlow(color: Color, center: Offset, radius: Float) {
    if (color.alpha == 0f) return
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(0f to color, 0.45f to color.copy(alpha = color.alpha * 0.45f), 1f to Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private object StaticHalf : State<Float> {
    override val value: Float = 0.5f
}
