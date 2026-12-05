package app.duenorth.launcher.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/*
 * The frosted glass well: real backdrop blur, with graceful fallbacks.
 *
 *   GlowBackdrop  ──hazeSource(state)──▶  captured into a layer
 *                                            │ blur 26dp, saturation 140%, tint
 *   GlassWell     ──hazeBlur(state)───────▶  drawn here, under the text
 *
 * Haze (dev.chrisbanes.haze) does the work with Android's RenderEffect, on
 * the GPU. What happens where:
 *
 *   normal            → real blur + translucent tint (spec: rgba(…,.40) + blur 26)
 *   blur unavailable  → Haze draws `fallbackColorEffect`: a more opaque tint,
 *                       so text stays readable without the blur
 *   high contrast     → no blur at all: a solid surface (spec "Settings")
 */

/** Saturation 140%, like the mockup's `backdrop-filter: saturate(140%)`. */
private val Saturate140 = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.4f) })

/**
 * The frosted material itself: blur + saturation + tint, or a solid fill in
 * high contrast. Shared by the well and the strip under the bottom buttons,
 * so both always look like the same sheet of glass.
 */
@Composable
private fun rememberFrost(hazeState: HazeState): Modifier {
    val colors = DueNorthTheme.colors

    // The colours animate when the theme changes. rememberUpdatedState + reading
    // `.value` inside the style block lets Haze pick up each new colour on the
    // next frame WITHOUT rebuilding the style or recomposing.
    val tint by rememberUpdatedState(colors.wellFill)
    val fallback by rememberUpdatedState(colors.wellFallback)
    val style = remember {
        HazeBlurStyle {
            blurRadius(DueNorthLayout.GlassBlur)
            // Fine grain on the glass: the "frosted" texture you can see (and it stops gradients banding).
            noiseFactor(DueNorthLayout.GlassNoise)
            colorEffects(listOf(HazeColorEffect.colorFilter(Saturate140), HazeColorEffect.tint(tint)))
            fallbackColorEffect(HazeColorEffect.tint(fallback))
        }
    }

    return if (colors.solidSurfaces) {
        Modifier.background(colors.wellFill)
    } else {
        Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = style)
    }
}

/** The well: frosted glass with a soft highlight on its bottom edge and a 1px lip. */
@Composable
fun GlassWell(hazeState: HazeState, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    Box(
        modifier
            .then(rememberFrost(hazeState))
            // Light catching the sloped bottom edge (spec: inset 0 -10 16 -12).
            .innerShadow(RectangleShape, Shadow(radius = 16.dp, color = colors.wellHighlight, offset = DpOffset(0.dp, (-10).dp)))
            // The 1px lip just under the well (spec: 0 1px 0).
            .drawBehind {
                val y = size.height + 0.5.dp.toPx()
                drawLine(colors.wellLip, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            },
    )
}

/**
 * The same glass under the bottom buttons, so a photo behind never shows
 * through unfrosted. Plain: the well's highlight and lip mark where they meet.
 */
@Composable
fun GlassBase(hazeState: HazeState, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    Box(
        modifier
            .then(rememberFrost(hazeState))
            // Redraw the well's 1px lip on top: this sheet is drawn after the well and would hide it.
            .drawWithContent {
                drawContent()
                val y = 0.5.dp.toPx()
                drawLine(colors.wellLip, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            },
    )
}
