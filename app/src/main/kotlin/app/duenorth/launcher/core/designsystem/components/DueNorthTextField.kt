package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * The one text field every screen uses: the words sit in a small rounded pane
 * of frosted glass, with an accent cursor and a grey placeholder. Use this
 * instead of BasicTextField directly.
 *
 * The frosted pane, back to front (all drawn inside the field's rounded shape):
 *
 *   glass well (already blurred)  ─▶ what's behind every screen
 *   fieldFill                     ─▶ a milky, see-through tint, lighter than the well
 *   grain                         ─▶ the glass's fine noise, faint: "frosted", not flat grey
 *   1dp edge                      ─▶ fieldEdge, brightening to fieldEdgeFocused while you type
 *
 *   ╭──────────────────────────╮
 *   │ search…                  │   ← idle: soft edge
 *   ╰──────────────────────────╯
 *   ╭──────────────────────────╮
 *   │ hello wor|               │   ← focused: the edge lights up (a colour fade,
 *   ╰──────────────────────────╯      so it's the same with reduce motion on)
 *
 * The blur itself comes from the glass well underneath (Glass.kt): every screen
 * already sits on it, so the pane only adds tint, grain and an edge, which
 * costs nothing extra on the GPU. High contrast draws a solid pane, no grain.
 *
 * Why it exists: right-handed mode mirrors the whole app by switching the
 * layout direction to right-to-left (see DueNorthShell). That's great for
 * rows and padding, but a text field inherits it too, and an RTL text field
 * starts the cursor on the right, jumps it around as English text arrives,
 * and parks trailing spaces on the wrong side.
 *
 * So inside the field we put the layout direction back to left-to-right and
 * pin the text direction to LTR. The field still sits wherever its parent
 * places it (the mirroring outside is untouched); only the typing inside
 * behaves like an ordinary left-to-right text box.
 *
 *   right-handed screen         inside the field
 *   ┌───────────────────┐       ┌───────────────────┐
 *   │          row ▸    │       │ hello wor|        │  ← always starts left,
 *   │  (←) search…      │       └───────────────────┘    cursor moves right
 *   └───────────────────┘
 */
@Composable
fun DueNorthTextField(
    state: TextFieldState,
    placeholder: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    inputTransformation: InputTransformation? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val colors = DueNorthTheme.colors
    // An InteractionSource is how a Compose control reports what's happening to it
    // (pressed, focused, dragged). We hand one to the field and watch it for focus.
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val edge by animateColorAsState(
        targetValue = if (focused) colors.fieldEdgeFocused else colors.fieldEdge,
        animationSpec = tween(DueNorthMotion.CROSSFADE_MS),
        label = "fieldEdge",
    )
    val shape = RoundedCornerShape(DueNorthLayout.FieldCorner)
    val grain = rememberGrainBrush()
    // TextDirection.Ltr: the paragraph is left-to-right no matter what's typed,
    // so an empty field and a full one put the cursor in the same place.
    val style = textStyle.copy(textDirection = TextDirection.Ltr)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            state = state,
            lineLimits = lineLimits,
            inputTransformation = inputTransformation,
            textStyle = style,
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            interactionSource = interactions,
            modifier = modifier,
            // The decorator draws everything around the editable text: here, the frosted pane.
            decorator = { innerTextField ->
                Box(
                    Modifier
                        .clip(shape)
                        .background(colors.fieldFill)
                        .then(
                            if (colors.solidSurfaces) Modifier
                            else Modifier.background(grain, alpha = DueNorthLayout.FIELD_GRAIN_ALPHA),
                        )
                        .border(DueNorthLayout.FieldEdge, edge, shape)
                        .padding(horizontal = DueNorthLayout.FieldPaddingX, vertical = DueNorthLayout.FieldPaddingY),
                ) {
                    if (state.text.isEmpty()) Text(placeholder, style = style.copy(color = colors.textSecondary))
                    innerTextField()
                }
            },
        )
    }
}
