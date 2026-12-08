package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * Due North's toggle switch: a pill-shaped track with a round thumb.
 *
 *   off   ( ○      )   outlined track, thumb at the start, secondary colour
 *   on    (      ● )   track filled with the accent, thumb slides to the end
 *   locked             drawn "on" at half strength: a guarantee, not a choice
 *
 * The accent fill is data ("this is on"), which is what the accent is for.
 * It only draws; the row around it ([ToggleRow]) handles the tap, so the
 * whole row is one big target and TalkBack reads it as one switch.
 * With reduce motion, the thumb jumps and only the colours cross-fade.
 */
@Composable
fun ToggleSwitch(on: Boolean, modifier: Modifier = Modifier, locked: Boolean = false) {
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    val travel = DueNorthLayout.SwitchWidth - DueNorthLayout.SwitchHeight
    val thumbOffset by animateDpAsState(
        targetValue = if (on) travel else 0.dp,
        animationSpec = if (fullMotion) tween(DueNorthMotion.SWITCH_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "switchThumb",
    )
    val track by animateColorAsState(
        if (on) colors.accent else Color.Transparent,
        tween(if (fullMotion) DueNorthMotion.SWITCH_MS else DueNorthMotion.CROSSFADE_MS),
        label = "switchTrack",
    )
    val thumb by animateColorAsState(
        if (on) colors.background else colors.textSecondary,
        tween(if (fullMotion) DueNorthMotion.SWITCH_MS else DueNorthMotion.CROSSFADE_MS),
        label = "switchThumbColour",
    )
    val outline by animateColorAsState(
        if (on) colors.accent else colors.textSecondary,
        tween(if (fullMotion) DueNorthMotion.SWITCH_MS else DueNorthMotion.CROSSFADE_MS),
        label = "switchOutline",
    )
    // The thumb sits centred in a square the height of the track, which slides along it.
    val inset = (DueNorthLayout.SwitchHeight - DueNorthLayout.SwitchThumb) / 2
    Box(
        modifier
            .alpha(if (locked) DueNorthMotion.LOCKED_SWITCH_ALPHA else 1f)
            .size(DueNorthLayout.SwitchWidth, DueNorthLayout.SwitchHeight)
            .background(track, CircleShape)
            .border(DueNorthLayout.SwitchStroke, outline, CircleShape),
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset + inset, y = inset)
                .size(DueNorthLayout.SwitchThumb)
                .background(thumb, CircleShape),
        )
    }
}

/**
 * A setting with a toggle at the end:
 *
 *   status lines                                ( ●)
 *   one line of live data under each row
 *
 * Tapping anywhere on the row runs [onClick]. A null [onClick] means locked
 * (shown on, dimmed, not tappable). [stateWord] is what TalkBack says
 * ("on", "off", "always").
 */
@Composable
fun ToggleRow(
    title: String,
    sub: String?,
    on: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    stateWord: String = if (onClick == null) "always" else if (on) "on" else "off",
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClickLabel = "change $title", role = Role.Switch, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.TapTarget)
            .then(clickModifier)
            .semantics(mergeDescendants = true) { stateDescription = stateWord }
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.SettingRowPaddingVertical),
        horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.IconGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.itemNameSmall, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = type.status, color = colors.textSecondary)
        }
        ToggleSwitch(on = on, locked = onClick == null)
    }
}
