package app.duenorth.launcher.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.launch

/**
 * Due North's press feedback: instead of Material's ripple, a pressed item
 * fades to 55% opacity over 150 ms (spec: "Row press").
 *
 * Compose calls this an *Indication*. The theme installs it as the default
 * (LocalIndication), so every plain `Modifier.clickable { }` gets it for free.
 *
 * It's written as a Modifier.Node, the modern, allocation-light way to build
 * modifiers: one small object per clickable that listens for presses and
 * draws its content through a translucent layer.
 */
object PressFade : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressFadeNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = javaClass.hashCode()
}

private class PressFadeNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode {

    private val alpha = Animatable(1f)
    private val layerPaint = Paint()

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                val target = when (interaction) {
                    is PressInteraction.Press -> DueNorthMotion.PRESSED_ALPHA
                    is PressInteraction.Release, is PressInteraction.Cancel -> 1f
                    else -> return@collect
                }
                launch { alpha.animateTo(target, tween(DueNorthMotion.ROW_PRESS_MS)) }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val a = alpha.value // reading state here re-draws (not re-composes) on change
        if (a >= 1f) {
            drawContent()
            return
        }
        layerPaint.alpha = a
        drawIntoCanvas { canvas ->
            canvas.saveLayer(size.toRect(), layerPaint)
            drawContent()
            canvas.restore()
        }
    }
}
