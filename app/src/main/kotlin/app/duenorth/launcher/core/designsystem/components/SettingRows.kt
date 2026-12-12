package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.data.settings.Hand
import kotlinx.coroutines.flow.drop

/*
 * The building blocks of a settings category (R7 settings mockup):
 *
 *   status lines                            ( ●)    ← ToggleRow (ToggleSwitch.kt)
 *   one line of live data under each row
 *
 *   MODE                                            ← ChoiceRow
 *   dark   light
 *
 *   0 bytes sent                                    ← DetailRow
 *   ever. due north has no internet permission
 */


/** One word in a [ChoiceRow]. */
data class ChoiceWord(val label: String, val selected: Boolean, val onPick: () -> Unit)

/**
 * Pick one: a title (and an optional [sub] line), then a row of words. The
 * chosen word is in the accent (it's data: the current value); the rest are
 * secondary.
 *
 *   text size
 *   try it, the list resizes
 *   small   default   large
 *
 * The title is a row title, not a small-caps label: small caps are kept for
 * section headings, so the two levels never look alike.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceRow(label: String, words: List<ChoiceWord>, modifier: Modifier = Modifier, sub: String = "") {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    Column(modifier.fillMaxWidth().padding(top = DueNorthLayout.SettingRowPaddingVertical)) {
        Column(Modifier.padding(horizontal = DueNorthLayout.RowInset)) {
            Text(label, style = type.itemNameSmall, color = colors.text)
            if (sub.isNotEmpty()) Text(sub, style = type.status, color = colors.textSecondary)
        }
        // The words keep their reading order ("small default large") even when the
        // layout is mirrored for the right hand; they just line up on the right instead.
        val alignRight = DueNorthTheme.hand == Hand.Right
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = DueNorthLayout.RowInset),
                horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.ChoiceGap, if (alignRight) Alignment.End else Alignment.Start),
                verticalArrangement = Arrangement.Center,
            ) {
                words.forEach { word ->
                    Text(
                        text = word.label,
                        style = type.choiceWord,
                        color = if (word.selected) colors.accentText else colors.textSecondary,
                        modifier = Modifier
                            .heightIn(min = DueNorthLayout.ChoiceMinHeight)
                            .selectable(selected = word.selected, role = Role.RadioButton, onClick = word.onPick)
                            .padding(vertical = DueNorthLayout.RowInset)
                            .align(Alignment.CenterVertically),
                    )
                }
            }
        }
    }
}

/**
 * The heading of a settings section: clear space and a hairline above, then
 * the small-caps label. The first section on a screen skips the space and
 * line, so the list still starts right under the title.
 *
 *   reduce motion ................ on
 *
 *   ──────────────────────────────────        ← hairline, in the middle of SectionGap
 *
 *   BACKUP
 */
@Composable
fun SettingsSectionHeader(text: String, first: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        if (!first) {
            Spacer(Modifier.height(DueNorthLayout.SectionGap / 2))
            Box(
                Modifier
                    .padding(horizontal = DueNorthLayout.RowInset)
                    .fillMaxWidth()
                    .height(DueNorthLayout.Hairline)
                    .background(DueNorthTheme.colors.hairline),
            )
            // SectionLabel adds LabelTop itself, so subtract it to keep the line centred.
            Spacer(Modifier.height((DueNorthLayout.SectionGap / 2 - DueNorthLayout.LabelTop).coerceAtLeast(0.dp)))
        }
        SectionLabel(text)
    }
}

/** A title with a line of detail under it. Accent detail = data; tappable if [onClick] is set. */
@Composable
fun DetailRow(title: String, detail: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.TapTarget)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.SettingRowPaddingVertical),
    ) {
        Text(title, style = type.itemNameSmall, color = colors.text)
        AnimatedContent(
            targetState = detail,
            transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
            label = "detail",
        ) { text -> Text(text, style = type.status, color = colors.accentText) }
    }
}

/** A [DetailRow] that opens in place to show [lines] (no extra navigation depth). */
@Composable
fun ExpandableRow(title: String, detail: String, lines: List<String>, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val fullMotion = DueNorthTheme.motion.fullMotion
    Column(modifier) {
        DetailRow(title, detail, onClick = { expanded = !expanded })
        AnimatedVisibility(
            visible = expanded,
            enter = if (fullMotion) fadeIn() + expandVertically() else fadeIn(),
            exit = if (fullMotion) fadeOut() + shrinkVertically() else fadeOut(),
        ) {
            Column(Modifier.padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.RowInset)) {
                lines.forEach { line ->
                    Text(line, style = DueNorthTheme.type.status, color = DueNorthTheme.colors.textSecondary)
                }
            }
        }
    }
}

/**
 * A setting you type: a title and hint, then a bare field (no box, accent
 * cursor), like the search fields.
 *
 *   scrolling text
 *   glides slowly across the top of home, above the day
 *   good morning, dustin.
 *   don't forget the keys|      ← wraps and grows to a few lines; enter adds a line
 *
 * Every keystroke is saved as you type (optimistically, like the switches),
 * so there's no save button and nothing to lose. [maxLength] caps it.
 *
 * Paste works the usual Android ways: long-press the field (or tap the
 * cursor handle) for "paste", or use the keyboard's clipboard. A paste longer
 * than [maxLength] is trimmed to fit rather than refused (Compose's built-in
 * maxLength filter rejects the whole paste, which looks like paste is broken).
 *
 * TextFieldState is Compose's text model: the field edits it directly, and
 * snapshotFlow turns its changes into a stream we pass on to [onValueChange].
 */
@Composable
fun TextEntryRow(
    title: String,
    sub: String,
    value: String,
    placeholder: String,
    maxLength: Int,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    // Seeded once from the saved value; after that the field owns the text.
    val state = rememberTextFieldState(initialText = value)
    // The newest callback, even though the collector below is started only once.
    val latestOnChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .drop(1) // the first value is what was already saved
            .collect { latestOnChange(it) }
    }
    val fieldStyle = type.switchWord.copy(color = colors.text)
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.TapTarget)
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.SettingRowPaddingVertical),
    ) {
        Text(title, style = type.itemNameSmall, color = colors.text)
        Text(sub, style = type.status, color = colors.textSecondary)
        DueNorthTextField(
            state = state,
            placeholder = placeholder,
            // Wraps onto several lines; past MAX_LINES it scrolls inside the field.
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = TEXT_ENTRY_MAX_LINES),
            inputTransformation = remember(maxLength) { TrimToLength(maxLength) },
            textStyle = fieldStyle,
            // Sentence capitals off: everything shows lowercase anyway. Enter makes a new line.
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = DueNorthLayout.RowPaddingVertical)
                .semantics { contentDescription = title },
        )
    }
}

/** How tall a [TextEntryRow] grows before its text scrolls inside it. */
private const val TEXT_ENTRY_MAX_LINES = 6

/**
 * An InputTransformation runs on every edit (typing, paste, autocorrect)
 * before it lands in the field. This one keeps the first [max] characters,
 * so an over-long paste is cut short instead of thrown away.
 */
private class TrimToLength(private val max: Int) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        if (length > max) replace(max, length, "") // drop everything past the limit
    }
}
