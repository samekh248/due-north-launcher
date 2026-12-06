package app.duenorth.launcher.core.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * A bare, lowercase search field: just words and an accent cursor, no box.
 * Used by all apps and settings search.
 *
 * [state] is Compose's state-based text model: the field edits it directly
 * and synchronously as you type, so typing never lags; callers just observe it.
 */
@Composable
fun SearchField(
    state: TextFieldState,
    placeholder: String,
    autoFocus: Boolean,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Search,
    onAction: () -> Unit = {},
) {
    val colors = DueNorthTheme.colors
    val style = DueNorthTheme.type.switchWord.copy(color = colors.text)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) focusRequester.requestFocus() }

    BasicTextField(
        state = state,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = style,
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = imeAction, autoCorrectEnabled = false),
        onKeyboardAction = { onAction() },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.RowPaddingVertical)
            .focusRequester(focusRequester),
        decorator = { innerTextField ->
            Box {
                if (state.text.isEmpty()) Text(placeholder, style = style.copy(color = colors.textSecondary))
                innerTextField()
            }
        },
    )
}

/**
 * A search field with its list, arranged for the current hand setting:
 *
 *   two-handed            one-handed
 *   ┌──────────────┐      ┌──────────────┐
 *   │ search…      │      │              │
 *   │ row          │      │ row          │  ← short lists sit at the bottom
 *   │ row          │      │ row          │
 *   │              │      │ search…  (→) │  ← in the arrow's strip (BottomStrip),
 *   └──────────────┘      └──────────────┘     rides up with the keyboard
 *
 * [listAtBottom] pins a short list to the bottom in two-handed mode too
 * (settings does this so its rows end on the same line as home's).
 */
@Composable
fun SearchWithList(
    search: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    listAtBottom: Boolean = false,
    list: @Composable BoxScope.() -> Unit,
) {
    val oneHanded = DueNorthTheme.hand.oneHanded
    if (oneHanded) BottomStrip(search)
    Column(modifier) {
        if (!oneHanded) search()
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = if (oneHanded || listAtBottom) Alignment.BottomStart else Alignment.TopStart,
            content = list,
        )
    }
}
