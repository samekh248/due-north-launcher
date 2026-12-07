package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.data.settings.Hand
import kotlinx.coroutines.flow.drop

/*
 * The building blocks of a settings category (R7 settings mockup). Settings
 * are words, not widgets:
 *
 *   status lines                              on    ← WordSwitchRow
 *   one line of live data under each pin
 *
 *   MODE                                            ← ChoiceRow
 *   dark   light
 *
 *   0 bytes sent                                    ← DetailRow
 *   ever. due north has no internet permission
 */

/** How a setting's value word looks (spec: "switches are words"). */
enum class WordTone {
    /** "on", or a chosen value: accent colour. */
    Active,
    /** "off": secondary colour. */
    Inactive,
    /** "always": a locked guarantee. Accent, because it's a fact about your data. */
    Locked,
}

/**
 * A setting whose control is a word. Tapping runs [onClick] (toggle or ask
 * the system). A null [onClick] means read-only. The title and the word
 * share a baseline, like the mockup.
 */
@Composable
fun WordSwitchRow(
    title: String,
    sub: String?,
    word: String,
    tone: WordTone,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    val wordColor = when (tone) {
        WordTone.Active, WordTone.Locked -> colors.accentText
        WordTone.Inactive -> colors.textSecondary
    }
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
            .semantics(mergeDescendants = true) { stateDescription = word }
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.SettingRowPaddingVertical),
        horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.IconGap),
    ) {
        Column(Modifier.weight(1f).alignBy(FirstBaseline)) {
            Text(title, style = type.itemNameSmall, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = type.status, color = colors.textSecondary)
        }
        AnimatedContent(
            targetState = word,
            transitionSpec = {
                if (fullMotion) {
                    (fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) + slideInVertically(tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo)) { it / 2 }) togetherWith
                        (fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) + slideOutVertically(tween(DueNorthMotion.FADE_OUT_MS)) { -it / 2 })
                } else {
                    fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
                }
            },
            label = "switchWord",
            modifier = Modifier.alignBy(FirstBaseline),
        ) { text ->
            Text(text = text, style = type.switchWord, color = wordColor)
        }
    }
}

/** One word in a [ChoiceRow]. [color] overrides the usual accent/secondary (accent swatches). */
data class ChoiceWord(val label: String, val selected: Boolean, val color: Color? = null, val onPick: () -> Unit)

/**
 * Pick one: a small-caps label over a row of words. The chosen word is in
 * the accent; the rest are secondary. With [swatches], each word is drawn in
 * its own colour and the chosen one grows (22 → 32sp), as in the mockup.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceRow(label: String, words: List<ChoiceWord>, swatches: Boolean, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    Column(modifier.fillMaxWidth()) {
        SectionLabel(label)
        // The words keep their reading order ("small default large") even when the
        // layout is mirrored for the right hand; they just line up on the right instead.
        val gap = if (swatches) DueNorthLayout.SwatchGap else DueNorthLayout.ChoiceGap
        val alignRight = DueNorthTheme.hand == Hand.Right
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = DueNorthLayout.RowInset),
                horizontalArrangement = Arrangement.spacedBy(gap, if (alignRight) Alignment.End else Alignment.Start),
                verticalArrangement = Arrangement.Center,
            ) {
                words.forEach { word ->
                    val baseStyle = if (swatches) DueNorthTheme.type.itemNameSmall else DueNorthTheme.type.choiceWord
                    val size by animateFloatAsState(
                        targetValue = if (swatches && word.selected) SWATCH_SELECTED_SP else baseStyle.fontSize.value,
                        animationSpec = if (fullMotion) tween(DueNorthMotion.CROSSFADE_MS) else snap(),
                        label = "choiceSize",
                    )
                    val color = word.color ?: if (word.selected) colors.accentText else colors.textSecondary
                    Text(
                        text = word.label,
                        style = baseStyle.copy(fontSize = size.sp, lineHeight = (size + 6).sp),
                        color = color,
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

private const val SWATCH_SELECTED_SP = 32f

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
        BasicTextField(
            state = state,
            // Wraps onto several lines; past MAX_LINES it scrolls inside the field.
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = TEXT_ENTRY_MAX_LINES),
            inputTransformation = remember(maxLength) { TrimToLength(maxLength) },
            textStyle = fieldStyle,
            cursorBrush = SolidColor(colors.accent),
            // Sentence capitals off: everything shows lowercase anyway. Enter makes a new line.
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = DueNorthLayout.RowPaddingVertical)
                .semantics { contentDescription = title },
            decorator = { innerTextField ->
                Box {
                    if (state.text.isEmpty()) Text(placeholder, style = fieldStyle.copy(color = colors.textSecondary))
                    innerTextField()
                }
            },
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
