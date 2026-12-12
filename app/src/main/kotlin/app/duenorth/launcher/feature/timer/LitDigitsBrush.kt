package app.duenorth.launcher.feature.timer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.lerp
import app.duenorth.launcher.core.designsystem.TimerDigitLight
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Paints the countdown digits lime, lit from the top left (see [TimerDigitLight]).
 *
 * Text in Compose can be painted with a Brush instead of a flat colour
 * (TextStyle(brush = …)). A ShaderBrush gets the text's size before it draws, so the
 * gradient always spans exactly the digits, whatever size FitDigits picked.
 *
 * The angle works like CSS's linear-gradient(160deg, …), which is how the
 * canvas mockup was drawn: the line runs through the centre, long enough that
 * the first and last colours just touch the corners.
 */
class LitDigitsBrush(accent: Color) : ShaderBrush() {

    private val lime = limeOf(accent)

    override fun createShader(size: Size): Shader {
        val radians = Math.toRadians(TimerDigitLight.ANGLE_DEG.toDouble())
        // Screen y points down, so CSS's "0deg = up" becomes (sin, -cos).
        val dx = sin(radians).toFloat()
        val dy = -cos(radians).toFloat()
        val half = (abs(size.width * dx) + abs(size.height * dy)) / 2f
        val centre = Offset(size.width / 2f, size.height / 2f)
        return LinearGradientShader(
            from = centre - Offset(dx * half, dy * half),
            to = centre + Offset(dx * half, dy * half),
            colors = listOf(TimerDigitLight.Highlight, TimerDigitLight.Highlight, lime, lime, TimerDigitLight.Lowlight),
            colorStops = listOf(0f, TimerDigitLight.HIGHLIGHT_STOP, TimerDigitLight.ACCENT_START, TimerDigitLight.ACCENT_END, 1f),
        )
    }

    // Brushes are compared to decide whether text needs repainting: equal accent, equal brush.
    override fun equals(other: Any?) = other is LitDigitsBrush && other.lime == lime
    override fun hashCode() = lime.hashCode()
}

/** The mode's accent pushed towards lime: the digits' main colour, and the start button's fill. */
fun limeOf(accent: Color): Color = lerp(accent, TimerDigitLight.Boost, TimerDigitLight.BOOST_FRACTION)
