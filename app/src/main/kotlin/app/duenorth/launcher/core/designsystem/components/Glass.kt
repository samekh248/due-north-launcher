package app.duenorth.launcher.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.luminosityMatrix
import app.duenorth.launcher.core.designsystem.then
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/*
 * The frosted glass well: real backdrop blur, with graceful fallbacks.
 *
 *   GlowBackdrop  ──hazeSource(state)──▶  captured into a layer
 *                                            │ 1 blur 26dp
 *                                            │ 2 saturation 140%
 *                                            │ 3 luminosity (Acrylic: evens out brightness)
 *                                            │ 4 tint + a whisper of accent
 *                                            │ 5 noise (grain)
 *   GlassWell     ──hazeBlur(state)───────▶  drawn here, under the text
 *
 * That's Microsoft's Acrylic recipe (backdrop → blur → luminosity → tint →
 * noise). Steps 2–4 are colour matrices and tints folded into the same GPU
 * pass as the blur, so the full recipe costs no more than a plain blur.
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
private val Saturate140Matrix = ColorMatrix().apply { setToSaturation(1.4f) }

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
    // The well's tint with a whisper of accent mixed in (drawn as one layer).
    val tint by rememberUpdatedState(colors.glassTint.compositeOver(colors.wellFill))
    val fallback by rememberUpdatedState(colors.wellFallback)
    // The luminosity target differs between dark and light, so the style is rebuilt when the mode flips.
    val style = remember(colors.glassLuminance) {
        // Saturate first, then even out brightness: two matrices merged into one filter.
        val saturateThenLuminosity = ColorFilter.colorMatrix(
            Saturate140Matrix.then(luminosityMatrix(DueNorthLayout.GlassLuminosity, colors.glassLuminance)),
        )
        HazeBlurStyle {
            blurRadius(DueNorthLayout.GlassBlur)
            // Fine grain on the glass: the "frosted" texture you can see (and it stops gradients banding).
            noiseFactor(DueNorthLayout.GlassNoise)
            colorEffects(listOf(HazeColorEffect.colorFilter(saturateThenLuminosity), HazeColorEffect.tint(tint)))
            fallbackColorEffect(HazeColorEffect.tint(fallback))
        }
    }

    return if (colors.solidSurfaces) {
        Modifier.background(colors.wellFill)
    } else {
        Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = style)
    }
}

/** The well: frosted glass over the whole screen, with a soft highlight along its bottom edge. */
@Composable
fun GlassWell(hazeState: HazeState, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    Box(
        modifier
            .then(rememberFrost(hazeState))
            // Light catching the sloped bottom edge (spec: inset 0 -10 16 -12).
            .innerShadow(RectangleShape, Shadow(radius = 16.dp, color = colors.wellHighlight, offset = DpOffset(0.dp, (-10).dp))),
    )
}
