package app.duenorth.launcher.core.designsystem.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import app.duenorth.launcher.core.designsystem.Decode
import app.duenorth.launcher.core.designsystem.DecodeClock
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.RowDecode

/**
 * One line of text that can arrive as alien symbols (see Decode.kt).
 * With [decode] null it's exactly a one-line Text.
 *
 * The real words are always there, laid out as usual: only the *drawing* changes.
 *
 *   the real text      m  u  s  i  c
 *   letters not ready     ▒     ▒  ▒     ← left out of the drawing…
 *   what you see       m  ｦ  s  ﾇ  ﾐ     ← …with a symbol in the same spot
 *
 * So nothing shifts as letters lock in, rows can be tapped from the first
 * frame, and TalkBack always reads the real name.
 */
@Composable
fun DecodingText(
    text: String,
    style: TextStyle,
    color: Color,
    decode: RowDecode?,
    modifier: Modifier = Modifier,
) {
    if (decode == null) {
        Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // Where each letter sits. Worked out once per layout, not once per frame.
    val letters by remember { derivedStateOf { layout?.let(::letterSpots).orEmpty() } }
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            val laidOut = layout
            if (!decode.clock.running || laidOut == null) {
                drawContent()
            } else {
                drawDecoding(decode.clock, decode.row, letters, laidOut, color)
            }
        },
    )
}

/** One letter's place in its line: [index] in the text, and its left and right edges in pixels. */
private class LetterSpot(val index: Int, val left: Float, val right: Float)

/** Every letter that gets a symbol. Spaces stay empty, and emoji (stored as two halves) stay themselves. */
private fun letterSpots(layout: TextLayoutResult): List<LetterSpot> {
    val text = layout.layoutInput.text
    // visibleEnd: a name cut short with "…" only has spots for the letters you can see.
    return (0 until layout.getLineEnd(0, visibleEnd = true)).mapNotNull { i ->
        if (text[i].isWhitespace() || text[i].isSurrogate()) return@mapNotNull null
        val box = layout.getBoundingBox(i)
        if (box.width > 0f) LetterSpot(i, box.left, box.right) else null
    }
}

private fun ContentDrawScope.drawDecoding(
    clock: DecodeClock,
    row: Int,
    letters: List<LetterSpot>,
    layout: TextLayoutResult,
    color: Color,
) {
    val now = clock.elapsedMs
    val text = layout.layoutInput.text.text
    val waiting = letters.filter { now < Decode.settlesAtMs(row, it.index, text.length) }

    // The real text, minus the letters still waiting.
    drawIntoCanvas { canvas ->
        canvas.save()
        waiting.forEach { canvas.clipRect(it.left, -size.height, it.right, size.height * 2, ClipOp.Difference) }
        drawContent()
        canvas.restore()
    }

    // A symbol over each of those, on the same baseline.
    val paint = clock.paint
    paint.textSize = layout.layoutInput.style.fontSize.toPx() * DueNorthMotion.DECODE_GLYPH_SCALE
    paint.color = color.copy(alpha = color.alpha * DueNorthMotion.DECODE_GLYPH_ALPHA).toArgb()
    waiting.forEach { letter ->
        val x = (letter.left + letter.right) / 2
        val symbol = Decode.glyphAt(now, text, letter.index).toString()
        // Mirrored, as in the film: that's what makes it look alien rather than Japanese.
        scale(scaleX = -1f, scaleY = 1f, pivot = Offset(x, 0f)) {
            drawIntoCanvas { it.nativeCanvas.drawText(symbol, x, layout.firstBaseline, paint) }
        }
    }
}
