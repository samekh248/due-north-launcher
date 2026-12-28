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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * Pivot words over a pager: the music hub's sections (44sp).
 * (Now playing's three words stay still instead: see PlayerPivots.)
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
 *   on home        home  artists  albums  playlists
 *   on playlists   playlists  home  artists  albums       ← the repeat
 *
 * Each word shows only once, though. The row holds two copies of every word, and
 * [pivotWordAlpha] shows just the ones from the current word up to its own repeat:
 *
 *   on artists     home    ARTISTS  ALBUMS  PLAYLISTS  HOME   artists  albums  playlists
 *                  hidden  └─────────── shown ───────────┘  hidden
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
            repeat(labels.size * 2) { place ->
                val index = place % labels.size
                val label = labels[index]
                val current = pager.currentPage
                val shown = place in current until current + labels.size
                Text(
                    text = label,
                    style = style,
                    color = if (place == current) colors.text else colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        // Follows your finger: as a word slides off the start, its repeat fades in at the end.
                        .graphicsLayer {
                            alpha = pivotWordAlpha(place, pager.currentPage + pager.currentPageOffsetFraction, labels.size)
                        }
                        .then(
                            if (place < labels.size) {
                                Modifier.onGloballyPositioned {
                                    val left = it.positionInParent().x
                                    val rowWidth = it.parentLayoutCoordinates?.size?.width ?: 0
                                    // Mirrored: measure from the row's right edge to the word's right edge.
                                    starts[index] = if (rtl) rowWidth - (left + it.size.width) else left
                                }
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (shown) {
                                Modifier.clickable(onClickLabel = "show $label", role = Role.Tab) { onPick(index) }
                            } else {
                                // Hidden copies: not tappable, and TalkBack doesn't read them out.
                                Modifier.clearAndSetSemantics { }
                            },
                        ),
                )
            }
        }
    }
}

/**
 * How visible the word at [place] in the doubled row is, with the pager at [position]
 * (1.5 = halfway from the second page to the third) and [count] different words.
 * 1 from the current word up to just before its repeat, 0 outside that, and in between
 * while swiping. A word and its repeat always add up to one, so at rest you see exactly one of them.
 */
internal fun pivotWordAlpha(place: Int, position: Float, count: Int): Float =
    minOf(place - position + 1f, position + count - place).coerceIn(0f, 1f)
