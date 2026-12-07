package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.unit.dp

/** Sizes for the press-and-hold menu (components/ContextMenu.kt). */
object ContextMenuTokens {
    /** Space between what you held and the menu. */
    val Gap = 8.dp
    val Corner = 20.dp
    val MinWidth = 220.dp
    /** Each word is a full-width target at least this tall (above the 48dp minimum). */
    val RowHeight = 52.dp
    val PaddingX = 20.dp
    val PaddingY = 12.dp
    val SheetPaddingY = 8.dp
    val TitleGap = 4.dp
    /** The sheet's hairline edge, and its opacity of the text colour. */
    val Edge = 1.dp
    const val EDGE_ALPHA = 0.14f
}
