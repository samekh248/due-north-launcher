package app.duenorth.launcher.core.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * The one text field every screen uses: bare words, an accent cursor and a
 * grey placeholder, no box. Use this instead of BasicTextField directly.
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
            modifier = modifier,
            decorator = { innerTextField ->
                Box {
                    if (state.text.isEmpty()) Text(placeholder, style = style.copy(color = colors.textSecondary))
                    innerTextField()
                }
            },
        )
    }
}
