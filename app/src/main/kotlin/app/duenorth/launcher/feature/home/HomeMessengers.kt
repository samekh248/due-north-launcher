package app.duenorth.launcher.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.apps.LaunchableApp

/*
 * Home's messages row with several messengers (design option A, "unfold in place"):
 *
 *   ☐ messages                         ⌄      tap
 *     7 new from 2 people                    ───▶   ☐ messages                ⌃
 *                                                     7 new from 2 people
 *                                                       signal
 *                                                       2 new from ana
 *                                                       whatsapp
 *                                                       5 new from family
 *                                                       messages
 *
 * Sub-items on home are words only, no icons (icons stay in all apps). Each
 * messenger is indented so its name lines up under the word "messages".
 * Tapping one opens it; tapping messages again, another row, or going back folds them away.
 */

/** One unfolded messenger: its name and its own unread line (accent). No icon, by design. */
@Composable
fun MessengerRow(app: LaunchableApp, status: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListRow(
        name = app.label.lowercase(),
        status = status,
        onClick = onClick,
        onClickLabel = "open ${app.label.lowercase()}",
        compact = true,
        modifier = modifier.padding(start = DueNorthLayout.IconSize + DueNorthLayout.IconGap),
    )
}

/** The small chevron right after the word "messages": flips up while the messengers are open. */
@Composable
fun UnfoldChevron(open: Boolean) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val angle by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        // Reduce motion: no turning, it just flips.
        animationSpec = if (fullMotion) tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "chevron",
    )
    LineIcon(
        DueNorthIcons.ChevronDown,
        contentDescription = null, // the row's click label already says "show" or "fold"
        size = DueNorthLayout.MiniGlyph,
        tint = DueNorthTheme.colors.textSecondary,
        // Read in graphicsLayer: the turn only redraws, it never recomposes.
        modifier = Modifier.graphicsLayer { rotationZ = angle },
    )
}
