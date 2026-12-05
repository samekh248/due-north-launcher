package app.duenorth.launcher.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * The basic list row used on home, all apps and settings:
 *
 *   ♪  music                     ← optional line icon + 27sp name
 *      northern lights · paused  ← optional status line, in the accent colour
 *
 * Press feedback (fade to 55%) comes from the theme's PressFade indication.
 */
@Composable
fun ListRow(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    status: String? = null,
    onClickLabel: String? = null,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) {
            // Decorative: the name already says what it is, so TalkBack skips the icon.
            LineIcon(icon, contentDescription = null)
        }
        Column {
            Text(name, style = type.itemName, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (status != null) {
                Text(status, style = type.status, color = colors.accentText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Small-caps heading, e.g. the letters in the A–Z list. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = DueNorthTheme.type.label,
        color = DueNorthTheme.colors.textSecondary,
        modifier = modifier.padding(start = 22.dp, top = 18.dp, bottom = 4.dp),
    )
}
