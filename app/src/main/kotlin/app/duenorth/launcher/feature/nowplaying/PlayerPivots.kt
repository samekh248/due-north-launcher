package app.duenorth.launcher.feature.nowplaying

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.pivot
import kotlin.math.abs

/**
 * Now playing's "now playing  up next  lyrics". The words never move; only the
 * highlight does, following your finger from one word to the next as you swipe:
 *
 *   NOW PLAYING  up next  lyrics
 *   now playing  UP NEXT  lyrics
 *   now playing  up next  LYRICS
 *
 * All three must always be in sight, so when the line is too short for them at full
 * size (the back arrow takes some of it), words and gaps shrink together until they fit.
 */
@Composable
fun PlayerPivots(
    pager: PagerState,
    labels: List<String>,
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
) {
    val colors = DueNorthTheme.colors
    val fullStyle = DueNorthTheme.type.pivot
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // BoxWithConstraints tells us the width we've been given before we lay out what's inside.
    BoxWithConstraints(modifier.fillMaxWidth().height(MusicLayout.PlayerPivotRowHeight)) {
        val roomPx = constraints.maxWidth
        val scale = remember(labels, fullStyle, roomPx, density, measurer) {
            val gapsPx = with(density) { MusicLayout.PivotGap.toPx() } * (labels.size - 1)
            largestScaleThatFits(roomPx.toFloat()) { scale ->
                val style = fullStyle.scaledBy(scale)
                labels.sumOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width } + gapsPx * scale
            }
        }
        val style = remember(fullStyle, scale) { fullStyle.scaledBy(scale) }

        Row(
            Modifier.fillMaxHeight().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(MusicLayout.PivotGap * scale),
        ) {
            labels.forEachIndexed { index, label ->
                Box(
                    // The whole height of the line is tappable, not just the letters.
                    Modifier
                        .fillMaxHeight()
                        .selectable(selected = pager.currentPage == index, role = Role.Tab) { onPick(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = label,
                        style = style,
                        maxLines = 1,
                        softWrap = false,
                        // A colour given as a function is read while drawing: swiping only redraws the words.
                        color = {
                            val position = pager.currentPage + pager.currentPageOffsetFraction
                            lerp(colors.textSecondary, colors.text, pivotHighlight(index, position))
                        },
                    )
                }
            }
        }
    }
}

/**
 * How lit the word at [index] is, with the pager at [position] (0.5 = halfway from the
 * first page to the second): 1 on its own page, fading to 0 one page away.
 */
internal fun pivotHighlight(index: Int, position: Float): Float = (1f - abs(index - position)).coerceIn(0f, 1f)

/** The largest scale, from 1 down in small steps, at which [widthAt] is no wider than [room]. */
internal fun largestScaleThatFits(room: Float, widthAt: (scale: Float) -> Float): Float {
    val steps = generateSequence(1f) { it - SCALE_STEP }.takeWhile { it > MIN_SCALE }
    return steps.firstOrNull { widthAt(it) <= room } ?: MIN_SCALE
}

private const val SCALE_STEP = 0.02f
private const val MIN_SCALE = 0.3f

private fun TextStyle.scaledBy(scale: Float): TextStyle =
    copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)
