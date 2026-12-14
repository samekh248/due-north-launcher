package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.ambientFrameRate
import app.duenorth.launcher.core.designsystem.rememberAmbientDrift
import app.duenorth.launcher.core.designsystem.rememberTilt
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Everything behind the glass, back to front:
 *
 *   1. your photo, if you picked one (settings › look › background image)
 *   2. two soft coloured glows (accent + violet), slowly drifting on a 20 s
 *      loop (spec "Background glows" + "Motion")
 *
 * Tilt parallax moves the layers by different amounts: the photo a little,
 * the accent glow more, the violet glow the opposite way. Things at
 * different "depths" sliding past each other is what makes it read as 3D,
 * even through the blur.
 *
 * Performance note: each glow is a radial gradient that fades to transparent,
 * which *looks* like a heavily blurred circle but costs nothing to draw. All
 * animated values are read inside the Canvas draw block, so motion only
 * re-draws; it never re-composes. Drift and tilt stop with reduce motion,
 * battery saver, or settings › look › glow drift off.
 *
 * The shell marks this layer as the Haze "source": it's what the frosted
 * glass well blurs. (The text on the glass is never blurred.)
 */
@Composable
fun GlowBackdrop(image: ImageBitmap?, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    val ambient = DueNorthTheme.motion.ambientMotion
    // Stepped a pixel at a time instead of every frame (AmbientDrift.kt). The
    // accent glow travels the furthest: GLOW_DRIFT_X of the screen's width.
    val screenWidthPx = LocalConfiguration.current.screenWidthDp * LocalDensity.current.density
    val drift: State<Float> = if (ambient) {
        rememberAmbientDrift(true, DueNorthMotion.GLOW_DRIFT_MS, screenWidthPx * GLOW_DRIFT_X)
    } else {
        remember { StaticHalf } // still: the glows rest halfway along their drift
    }

    // Tilt parallax shares the ambient-motion switch with drift. Runs if there's anything to move.
    val tilt = rememberTilt(enabled = ambient && (image != null || colors.glowAccent.alpha > 0f))

    // When the picture changes (a new photo, or album art as songs change),
    // the new one fades in over the old one; with none, the old one fades out.
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    var leaving by remember { mutableStateOf<ImageBitmap?>(null) }
    val imageAlpha = remember { Animatable(0f) }
    LaunchedEffect(image) {
        if (image === shown) return@LaunchedEffect
        leaving = shown
        shown = image
        imageAlpha.snapTo(0f)
        imageAlpha.animateTo(1f, tween(DueNorthMotion.THEME_CHANGE_MS))
        leaving = null
    }

    // Drift never stops: ask for ~60 frames a second instead of 120 (FrameRate.kt).
    Canvas(modifier.ambientFrameRate(ambient)) {
        val t = drift.value // read inside the draw block → only redraws, never recomposes
        val shift = Offset(tilt.value.x, tilt.value.y) * DueNorthMotion.TiltShift.toPx()

        val incoming = shown
        val outgoing = leaving
        // The old picture stays solid under a new one, or fades out if nothing replaces it.
        if (outgoing != null) {
            drawCover(outgoing, offset = shift * PHOTO_DEPTH, alpha = if (incoming == null) 1f - imageAlpha.value else 1f)
        }
        if (incoming != null) drawCover(incoming, offset = shift * PHOTO_DEPTH, alpha = imageAlpha.value)

        // Over a photo the glows are a tint, not the main event.
        val glowStrength = if (incoming != null || outgoing != null) GLOW_OVER_PHOTO else 1f
        // Sizes and positions follow the mockup: a 340dp accent circle blurred 90 (top-right)
        // and a 300dp violet circle blurred 100 (bottom-left). Radius ≈ circle radius + blur.
        drawGlow(
            colors.glowAccent.copy(alpha = colors.glowAccent.alpha * glowStrength),
            Offset(size.width * (0.83f - GLOW_DRIFT_X * t), size.height * (0.32f + 0.03f * t)) + shift,
            GlowAccentRadius.toPx(),
        )
        drawGlow(
            colors.glowViolet.copy(alpha = colors.glowViolet.alpha * glowStrength),
            Offset(size.width * (0.10f + 0.06f * t), size.height * (0.73f - 0.03f * t)) - shift * 0.5f,
            GlowVioletRadius.toPx(),
        )
    }
}

/**
 * Draws [image] scaled to cover the whole area (like CSS `background-size:
 * cover`), plus enough extra that sliding it by the full tilt never shows an edge.
 */
private fun DrawScope.drawCover(image: ImageBitmap, offset: Offset, alpha: Float) {
    val margin = DueNorthMotion.TiltShift.toPx() * PHOTO_DEPTH * 2f
    val scale = max((size.width + margin) / image.width, (size.height + margin) / image.height)
    val w = image.width * scale
    val h = image.height * scale
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(((size.width - w) / 2f + offset.x).roundToInt(), ((size.height - h) / 2f + offset.y).roundToInt()),
        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
        alpha = alpha,
    )
}

private fun DrawScope.drawGlow(color: Color, center: Offset, radius: Float) {
    if (color.alpha == 0f) return
    drawCircle(
        brush = Brush.radialGradient(
            // A firm core, so the glow reads as a shape you can see move.
            colorStops = arrayOf(
                0f to color,
                0.35f to color,
                0.65f to color.copy(alpha = color.alpha * 0.4f),
                1f to Color.Transparent,
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private val GlowAccentRadius = 260.dp
private val GlowVioletRadius = 250.dp

/** The photo is the farthest layer: it moves 60% as much as the accent glow. */
private const val PHOTO_DEPTH = 0.6f

/** Glow opacity over a photo, relative to normal. */
private const val GLOW_OVER_PHOTO = 0.5f

private object StaticHalf : State<Float> {
    override val value: Float = 0.5f
}

/** How far the accent glow drifts sideways, as a fraction of the width. */
private const val GLOW_DRIFT_X = 0.09f
