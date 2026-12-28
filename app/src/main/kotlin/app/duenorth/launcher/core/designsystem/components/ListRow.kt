package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.RowDecode
import app.duenorth.launcher.core.designsystem.revealLight

/**
 * The basic list row used on home, all apps and the settings list:
 *
 *   ♪  music                     ← optional line icon + name (27sp, or 22sp when [compact])
 *                                   (a small glyph can follow the name: "messages ⌄")
 *      northern lights · paused  ← optional status line, in the accent colour
 *
 * When the status changes, the new words slide up into place and the old
 * ones slide away (a cross-fade with reduce motion). When it appears or goes
 * away, the row grows or shrinks smoothly instead of jumping.
 *
 * Press feedback (fade to 55%) comes from the theme's PressFade indication,
 * and the reveal light (edges lighting up near your finger) from revealLight().
 * The parent list supplies the 24dp side padding; the row adds 4dp.
 */
@Composable
fun ListRow(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    /** The line icon's colour. Home passes the icon colour from settings › look › icons. */
    iconTint: Color = DueNorthTheme.colors.text,
    status: String? = null,
    onClickLabel: String? = null,
    compact: Boolean = false,
    /** Replaces [icon] with your own leading content (home's music row shows album art here). */
    leading: (@Composable () -> Unit)? = null,
    /**
     * A small glyph that sits right after the name, on the same line (home's messages row: the
     * unfold chevron). If the name is too long it gets cut short with "…" so the glyph stays visible.
     */
    nameTrailing: (@Composable () -> Unit)? = null,
    /** Extra controls at the far end of the row (home's music row: play/pause, next). */
    trailing: (@Composable () -> Unit)? = null,
    /** Press and hold (all apps: pin to home). TalkBack offers it as a second action, named [onLongClickLabel]. */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    /** Home only: the words arrive as alien symbols (settings › look › matrix text). Null = plain text. */
    decode: RowDecode? = null,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) DueNorthLayout.CompactRowMinHeight else DueNorthLayout.RowMinHeight)
            // Fluent's Reveal: the row's edge lights up near your finger (RevealLight.kt).
            .revealLight()
            // combinedClickable = clickable plus press-and-hold. With no onLongClick it behaves exactly like clickable.
            .combinedClickable(
                onClickLabel = onClickLabel,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.RowPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.IconGap),
    ) {
        if (leading != null) {
            leading()
        } else if (icon != null) {
            // Decorative: the name already says what it is, so TalkBack skips the icon.
            LineIcon(icon, contentDescription = null, tint = iconTint)
        }
        // With trailing controls, the words take the space in between and the controls sit at the end.
        Column(if (trailing != null) Modifier.weight(1f) else Modifier) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.NameGlyphGap),
            ) {
                DecodingText(
                    text = name,
                    style = if (compact) type.itemNameSmall else type.itemName,
                    color = colors.text,
                    decode = decode,
                    // weight(fill = false): the name only takes the width it needs, but gives way
                    // (and ellipsizes) before it can push the glyph after it off the row.
                    modifier = if (nameTrailing != null) Modifier.weight(1f, fill = false) else Modifier,
                )
                nameTrailing?.invoke()
            }
            AnimatedContent(
                targetState = status,
                transitionSpec = {
                    if (fullMotion) {
                        (fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) + slideInVertically(tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo)) { it / 2 }) togetherWith
                            (fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) + slideOutVertically(tween(DueNorthMotion.FADE_OUT_MS)) { -it / 2 }) using
                            SizeTransform(clip = true)
                    } else {
                        fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) using
                            SizeTransform(clip = true) { _, _ -> snap() }
                    }
                },
                label = "status",
            ) { text ->
                if (text == null) {
                    Spacer(Modifier)
                } else {
                    DecodingText(text, style = type.status, color = colors.accentText, decode = decode)
                }
            }
        }
        trailing?.invoke()
    }
}

/** Small-caps heading, e.g. the letters in the A–Z list, or "MODE" in settings › look. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = DueNorthTheme.type.label,
        color = DueNorthTheme.colors.textSecondary,
        modifier = modifier.padding(start = DueNorthLayout.RowInset, top = DueNorthLayout.LabelTop, bottom = DueNorthLayout.LabelBottom),
    )
}
