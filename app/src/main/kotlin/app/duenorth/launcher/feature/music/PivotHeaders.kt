package app.duenorth.launcher.feature.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * Pivot words over a pager: the music hub's sections (44sp), and now
 * playing's "now playing · up next · lyrics" (30sp).
 *
 * The row slides so the current word sits at the start edge, and it follows
 * the pager continuously while your finger drags. (Only graphicsLayer reads
 * the scroll position: dragging redraws, never re-composes.) Because the row
 * moves by one word per page while the pages move a whole screen, the words
 * are a slower layer than the content: part of the panorama parallax.
 *
 * The words wrap round, like a panorama: after the last one the first ones
 * come again, so every section is always in sight and one tap away.
 *
 *   on home        home  artists  albums  songs  playlists
 *   on playlists   playlists  home  artists  albums …     ← the repeat
 */
@Composable
fun PivotHeaders(
    pager: PagerState,
    labels: List<String>,
    style: TextStyle,
    gap: Dp,
    rowHeight: Dp,
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
) {
    val colors = DueNorthTheme.colors
    // Right-handed mode mirrors the layout (right to left): the row starts at the right
    // edge and the words run leftwards, so "slide to the current word" goes the other way.
    //
    //   left to right   |home  artists  albums …          slides left  (−x)
    //   right to left    … albums  artists  home|         slides right (+x)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // How far each word starts from the row's start edge (left, or right when mirrored).
    val starts = remember(labels.size) { mutableStateListOf<Float>().apply { repeat(labels.size) { add(0f) } } }
    Box(
        modifier
            .fillMaxWidth()
            .height(rowHeight)
            .padding(start = DueNorthLayout.ContentPadding),
    ) {
        Row(
            // unbounded: every word is measured at its full width, even the ones past the
            // screen edge, so each has a real position to slide to (and to tap).
            Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .graphicsLayer {
                    val page = pager.currentPage
                    val fraction = pager.currentPageOffsetFraction
                    val from = starts.getOrElse(page) { 0f }
                    val toPage = (page + if (fraction >= 0) 1 else -1).coerceIn(0, labels.lastIndex)
                    val to = starts.getOrElse(toPage) { from }
                    val shift = from + (to - from) * kotlin.math.abs(fraction)
                    translationX = if (rtl) shift else -shift
                },
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { index, label ->
                val selected = pager.currentPage == index
                Text(
                    text = label,
                    style = style,
                    color = if (selected) colors.text else colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .onGloballyPositioned {
                            val left = it.positionInParent().x
                            val rowWidth = it.parentLayoutCoordinates?.size?.width ?: 0
                            // Mirrored: measure from the row's right edge to the word's right edge.
                            starts[index] = if (rtl) rowWidth - (left + it.size.width) else left
                        }
                        .clickable(onClickLabel = "show $label", role = Role.Tab) { onPick(index) },
                )
            }
            // The repeat: the same words again, after the last. Never the current one
            // (that's always the first copy), so they're all in the dimmer colour.
            labels.forEachIndexed { index, label ->
                Text(
                    text = label,
                    style = style,
                    color = colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clickable(onClickLabel = "show $label", role = Role.Tab) { onPick(index) },
                )
            }
        }
    }
}
