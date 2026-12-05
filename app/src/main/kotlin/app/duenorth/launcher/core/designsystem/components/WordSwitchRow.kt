package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/** How a setting's value word looks (spec: "switches are words"). */
enum class WordTone {
    /** "on", or a chosen value: accent colour. */
    Active,
    /** "off": secondary colour. */
    Inactive,
    /** "always": a locked guarantee, can't be changed. */
    Locked,
}

/**
 * A settings row whose control is a word instead of a toggle:
 *
 *   status lines ................ on
 *   reduce motion ............... off
 *   works offline ............... always
 *
 * Tapping runs [onClick] (toggle or cycle). A null [onClick] means read-only.
 */
@Composable
fun WordSwitchRow(
    label: String,
    word: String,
    tone: WordTone,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    wordColor: Color? = null,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val color = wordColor ?: when (tone) {
        WordTone.Active -> colors.accentText
        WordTone.Inactive -> colors.textSecondary
        WordTone.Locked -> colors.text
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClickLabel = "change $label", role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(clickModifier)
            .semantics(mergeDescendants = true) { stateDescription = word }
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = type.itemName,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AnimatedContent(
            targetState = word,
            transitionSpec = {
                fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
            },
            label = "switchWord",
        ) { text ->
            Text(text = text, style = type.switchWord, color = color)
        }
    }
}
