package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.unit.dp

/**
 * Design tokens for modes: the dots at the top of home, the picker they
 * unfold into, and the switch between two modes (canvas "Due North · Modes design").
 *
 *            ●  ○  ○  ○        ← one dot per mode, centred, 12dp under the camera
 *   ‹‹ your scrolling text ‹‹
 *   rows …
 */
object ModeLayout {
    /** The dot for the mode you're in (filled) and the others (outlined). */
    val ActiveDot = 8.dp
    val Dot = 7.dp
    val DotStroke = 1.2.dp
    val DotGap = 9.dp
    /** Space between the bottom of the camera cutout and the dots' centre line. */
    val BelowCutout = 16.dp
    /** With no cutout reported, the dots' centre sits this far below the top of the screen. */
    val FallbackTop = 40.dp
    /** The dots' tap target: they're tiny, the target isn't. */
    val TapHeight = 48.dp
    val TapPadding = 16.dp
    /** The mode's name, shown under the dots for a moment after a switch. */
    val NameGap = 10.dp

    /** The picker: rows start this far under the dots, and stand this far apart. */
    val PickerTop = 28.dp
    val PickerRowGap = 4.dp
    val PickerRowPadding = 12.dp
    val PickerRowRadius = 14.dp
    val PickerEdge = 1.dp
}

object ModeMotion {
    /** The dots unfold into the picker: each row grows out of the dots, 22 ms after the one above. */
    const val PICKER_OPEN_MS = 300
    const val PICKER_STAGGER_MS = 22
    /** …and fold back into them when you pick or go back. */
    const val PICKER_CLOSE_MS = 180

    /**
     * Switching modes (spec board "the switch, frame by frame"):
     *   old rows slip 24dp left and fade (ROWS_OUT_MS), then the new rows
     *   glide in from 28dp right and rise into place (ROWS_IN_MS, after a
     *   ROWS_OUT_MS pause). The accent cross-fades with the theme (THEME_CHANGE_MS).
     */
    const val ROWS_OUT_MS = 110
    const val ROWS_IN_MS = 260
    val RowsOutShift = 24.dp
    val RowsInShift = 28.dp

    /** How long the new mode's name stays under the dots after a switch. */
    const val NAME_FLASH_MS = 1500L

    /** The dots' opacity: the filled one, and the outlines. */
    const val ACTIVE_DOT_ALPHA = 0.55f
    const val DOT_ALPHA = 0.28f
    /** The picked row's fill and edge (the same light as reveal). */
    const val PICKED_FILL_ALPHA = 0.10f
    const val PICKED_EDGE_ALPHA = 0.55f
    const val ROW_EDGE_ALPHA = 0.16f
    /** The picker sheet over home (high contrast: solid). */
    const val SHEET_ALPHA = 0.72f
    const val SOLID_SHEET_ALPHA = 0.96f
}
