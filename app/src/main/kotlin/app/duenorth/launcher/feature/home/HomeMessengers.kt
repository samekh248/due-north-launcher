package app.duenorth.launcher.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.feature.allapps.AppIconView

/*
 * Home's messages row with several messengers (design option A, "unfold in place"):
 *
 *   ☐ messages                         ⌄      tap
 *     7 new from 2 people                    ───▶   ☐ messages                ⌃
 *                                                     7 new from 2 people
 *                                                     ▢ signal
 *                                                       2 new from ana
 *                                                     ▢ whatsapp
 *                                                       5 new from family
 *                                                     ▢ messages
 *
 * Each messenger is indented so its icon lines up under the word "messages".
 * Tapping one opens it; tapping messages again, another row, or going back folds them away.
 */

/** One unfolded messenger: its neutral app icon, name, and its own unread line (accent). */
@Composable
fun MessengerRow(app: LaunchableApp, status: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListRow(
        name = app.label.lowercase(),
        status = status,
        onClick = onClick,
        onClickLabel = "open ${app.label.lowercase()}",
        compact = true,
        leading = { AppIconView(app) },
        modifier = modifier.padding(start = DueNorthLayout.IconSize + DueNorthLayout.IconGap),
    )
}

/** The small chevron at the end of the messages row: flips up while the messengers are open. */
@Composable
fun UnfoldChevron(open: Boolean) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val angle by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        // Reduce motion: no turning, it just flips.
        animationSpec = if (fullMotion) tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo) else tween(0),
        label = "chevron",
    )
    LineIcon(
        DueNorthIcons.ChevronDown,
        contentDescription = null, // the row's click label already says "show" or "fold"
        size = DueNorthLayout.MiniGlyph,
        tint = DueNorthTheme.colors.textSecondary,
        modifier = Modifier.rotate(angle),
    )
}
