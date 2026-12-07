package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.duenorth.launcher.core.designsystem.ContextMenuTokens
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/*
 * A press-and-hold menu: a small sheet of words that pops up beside what
 * you held (an app in all apps, a row on home, a quick access bubble).
 *
 *   ┌──────────────────────────┐
 *   │ MAPS                     │  ← small-caps title: what this is about
 *   │ unpin from home          │
 *   │ add to quick access      │
 *   │ app info                 │
 *   └──────────────────────────┘
 *
 * It opens under the thing you held, or above it when there's no room
 * below, and grows out from that edge (scale 94% → 100% + fade, 160 ms;
 * a plain fade with reduce motion). Tap a word to do it; tap anywhere else
 * or press back to close.
 *
 * It's a Popup: its own small window on top of everything, so it can sit
 * over the acrylic and the arrow too. Popups are separate windows, so they
 * can't blur what's behind them: the sheet is the glass's fallback tint,
 * nearly opaque, which reads the same.
 */

/** One word in the menu. [enabled] false shows it greyed (e.g. "quick access is full"). */
@Immutable
data class ContextMenuItem(
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun ContextMenu(
    title: String,
    items: List<ContextMenuItem>,
    onDismiss: () -> Unit,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    val gapPx = with(LocalDensity.current) { ContextMenuTokens.Gap.roundToPx() }
    val position = remember(gapPx) { BesideAnchor(gapPx) }

    // Grows out of the edge nearest what you held.
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(DueNorthMotion.CROSSFADE_MS, easing = DueNorthMotion.EaseOutExpo)) }

    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        // focusable: back closes it, and a tap outside closes it instead of reaching home.
        properties = PopupProperties(focusable = true),
    ) {
        val shape = RoundedCornerShape(ContextMenuTokens.Corner)
        Column(
            Modifier
                .graphicsLayer {
                    val t = appear.value
                    alpha = t
                    if (fullMotion) {
                        val s = 0.94f + 0.06f * t
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0.5f, if (position.openedAbove) 1f else 0f)
                    }
                }
                .widthIn(min = ContextMenuTokens.MinWidth)
                .clip(shape)
                .background(colors.wellFallback.compositeOver(colors.background))
                .border(1.dp, colors.text.copy(alpha = ContextMenuTokens.EDGE_ALPHA), shape)
                .padding(vertical = ContextMenuTokens.SheetPaddingY),
        ) {
            Text(
                text = title.uppercase(),
                style = type.label,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(start = ContextMenuTokens.PaddingX, end = ContextMenuTokens.PaddingX, top = ContextMenuTokens.SheetPaddingY, bottom = ContextMenuTokens.TitleGap),
            )
            items.forEach { item ->
                Text(
                    text = item.label,
                    style = type.itemNameSmall,
                    color = if (item.enabled) colors.text else colors.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ContextMenuTokens.RowHeight)
                        .clickable(enabled = item.enabled, role = Role.Button) {
                            onDismiss()
                            item.onClick()
                        }
                        .padding(horizontal = ContextMenuTokens.PaddingX, vertical = ContextMenuTokens.PaddingY),
                )
            }
        }
    }
}

/**
 * Below the anchor when it fits, otherwise above. Lined up with the
 * anchor's left edge, kept on screen.
 */
private class BesideAnchor(private val gap: Int) : PopupPositionProvider {
    /** Which way it opened, so the grow animation starts from the right edge. */
    var openedAbove = false
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val below = anchorBounds.bottom + gap
        openedAbove = below + popupContentSize.height > windowSize.height
        val y = if (openedAbove) anchorBounds.top - gap - popupContentSize.height else below
        val x = anchorBounds.left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        return IntOffset(x, y.coerceAtLeast(0))
    }
}

