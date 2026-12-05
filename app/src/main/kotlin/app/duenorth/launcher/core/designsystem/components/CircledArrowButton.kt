package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons

/**
 * The 50dp circled arrow. Pointing right it opens all apps; when [pointsBack]
 * it rotates 180° (450 ms, ease-out-expo) and means "back".
 *
 * Because it lives in the persistent shell (not inside each screen), the same
 * button instance stays on screen across navigation, so the rotation animates
 * smoothly instead of the arrow popping.
 */
@Composable
fun CircledArrowButton(
    pointsBack: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    val rotation by animateFloatAsState(
        targetValue = if (pointsBack) 180f else 0f,
        animationSpec = if (fullMotion) {
            tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo)
        } else {
            snap()
        },
        label = "arrowRotation",
    )

    Box(
        modifier = modifier
            .size(DueNorthLayout.TapTarget) // tap target is larger than the 50dp circle
            .clip(CircleShape)
            .clickable(onClickLabel = contentDescription, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(DueNorthLayout.ArrowCircle)
                .border(DueNorthLayout.ArrowStroke, colors.text, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(
                icon = DueNorthIcons.ArrowRight,
                contentDescription = contentDescription,
                size = DueNorthLayout.ArrowGlyph,
                // graphicsLayer reads `rotation` during drawing only: the
                // animation runs without recomposing anything. A key Compose
                // performance habit.
                modifier = Modifier.graphicsLayer { rotationZ = rotation },
            )
        }
    }
}
