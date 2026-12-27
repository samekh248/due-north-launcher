package app.duenorth.launcher.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp

/**
 * How big now playing's square cover is: the full width of the screen, but never
 * more than [MusicLayout.CoverMaxHeightShare] of its height (a tablet, or an
 * unfolded phone), so the title and buttons always have room.
 *
 * Two places need the same answer: now playing, to draw the cover, and the shell,
 * to put the back arrow under it.
 */
@Composable
fun coverSide(): Dp {
    val window = LocalWindowInfo.current.containerSize // in pixels, behind the system bars too
    return with(LocalDensity.current) { minOf(window.width.toDp(), window.height.toDp() * MusicLayout.CoverMaxHeightShare) }
}
