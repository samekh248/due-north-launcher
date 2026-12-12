package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.data.settings.Hand

/*
 * Colour settings: a row of round swatches, then "custom colour".
 *
 *   accent
 *   orange · applies instantly                ← detail (accent: it's data)
 *   ◉  ●  ●  ●  ●  ●  ●  ●   ●  ●   (+)
 *   └ picked: a ring       └ yours   └ custom colour: opens the picker below
 *
 *   ┌ CUSTOM COLOUR ─────────────────────┐
 *   │ ┌────────────────────────────────┐ │   shade square: left→right = more colour,
 *   │ │ white            ○      colour │ │                 top→bottom = darker
 *   │ │ black                    black │ │
 *   │ └────────────────────────────────┘ │
 *   │ ═══════════════○══════════════════ │   hue bar: red → … → red
 *   │ ●  hex #3a7bff                done │
 *   │ reads clearly on dark and light    │
 *   └────────────────────────────────────┘
 *
 * The picker opens in place (no dialog, no extra screen), so every setting
 * stays two taps from home. The colour applies as you drag: optimistic, like
 * the switches. When the picker closes, the colour is kept in "your colours".
 */

/** One swatch: [label] is what TalkBack reads and what search matches. */
data class SwatchDot(val label: String, val color: Color, val selected: Boolean, val onPick: () -> Unit)

/**
 * A colour setting. [customStart] is the colour in use now: where the picker
 * starts, and what the custom swatch shows when none of [dots] is picked.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SwatchRow(
    title: String,
    detail: String,
    dots: List<SwatchDot>,
    customStart: Color,
    onCustomChange: (Color) -> Unit,
    onCustomDone: (Color) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    // rememberSaveable: the picker stays open across rotation and process death.
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    // Nothing in the row is picked → the colour in use came from the picker.
    val customSelected = dots.none { it.selected }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.SettingRowPaddingVertical),
    ) {
        Text(title, style = type.itemNameSmall, color = colors.text)
        Text(detail, style = type.status, color = colors.accentText)
        // Swatches keep their order even when right-handed mode mirrors the layout;
        // they just line up on the right, like the choice words do.
        val alignRight = DueNorthTheme.hand == Hand.Right
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = DueNorthLayout.SubGroupGap),
                horizontalArrangement = if (alignRight) Arrangement.End else Arrangement.Start,
            ) {
                dots.forEach { dot ->
                    Swatch(dot.label, dot.selected, onClick = {
                        pickerOpen = false
                        dot.onPick()
                    }) {
                        Box(
                            Modifier
                                .size(DueNorthLayout.Swatch)
                                .background(dot.color, CircleShape)
                                .border(DueNorthLayout.Hairline, colors.swatchEdge, CircleShape),
                        )
                    }
                }
                Swatch(
                    label = "custom colour",
                    selected = customSelected,
                    state = if (pickerOpen) "picker open" else null,
                    onClick = { pickerOpen = !pickerOpen },
                ) { CustomDot(showing = customStart.takeIf { customSelected }) }
            }
        }
        AnimatedVisibility(
            visible = pickerOpen,
            enter = if (fullMotion) {
                fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) + expandVertically(tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo))
            } else {
                fadeIn(tween(DueNorthMotion.CROSSFADE_MS))
            },
            exit = if (fullMotion) {
                fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) + shrinkVertically(tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo))
            } else {
                fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
            },
        ) {
            CustomColorPicker(
                start = customStart,
                onChange = onCustomChange,
                onDone = onCustomDone,
                onClose = { pickerOpen = false },
            )
        }
    }
}

/**
 * One swatch's tap area. The ring round the picked one fades and grows in,
 * so a new pick reads at a glance. Reduce motion: the ring only fades.
 */
@Composable
private fun Swatch(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    state: String? = null,
    dot: @Composable () -> Unit,
) {
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    val ring by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(DueNorthMotion.SWITCH_MS, easing = DueNorthMotion.EaseOutExpo),
        label = "swatchRing",
    )
    val ringSize = DueNorthLayout.Swatch + (DueNorthLayout.SwatchRingGap + DueNorthLayout.SwatchRing) * 2
    Box(
        Modifier
            .size(DueNorthLayout.SwatchTouch)
            // selectable: TalkBack reads it as a radio button, "selected" or not.
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = label
                if (state != null) stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(ringSize)
                .scale(if (fullMotion) 0.8f + 0.2f * ring else 1f)
                .border(DueNorthLayout.SwatchRing, colors.text.copy(alpha = ring), CircleShape),
        )
        dot()
    }
}

/**
 * The custom colour swatch: a ring of every hue with a "+" in the middle,
 * or, once you've picked your own colour, that colour.
 */
@Composable
private fun CustomDot(showing: Color?) {
    val colors = DueNorthTheme.colors
    if (showing != null) {
        Box(
            Modifier
                .size(DueNorthLayout.Swatch)
                .background(showing, CircleShape)
                .border(DueNorthLayout.Hairline, colors.swatchEdge, CircleShape),
        )
        return
    }
    Box(
        Modifier
            .size(DueNorthLayout.Swatch)
            .background(Brush.sweepGradient(HueStops), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(DueNorthLayout.Swatch - DueNorthLayout.SwatchRingGap * 3)
                .background(colors.background, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("+", style = DueNorthTheme.type.switchWord, color = colors.text)
        }
    }
}

/** Every hue, red round to red again: the hue bar and the custom swatch. Worked out, not hand-picked. */
private val HueStops: List<Color> = (0..360 step 30).map { Color.hsv(it.toFloat(), 1f, 1f) }

/** The hue bar's range. Color.hsv accepts 0–360. */
private const val MAX_HUE = 360f

/**
 * The picker itself. Hue, saturation and brightness ("HSV") are kept as three
 * numbers because that's what the square and the bar move; the hex field and
 * the saved setting are worked out from them.
 */
@Composable
private fun CustomColorPicker(
    start: Color,
    onChange: (Color) -> Unit,
    onDone: (Color) -> Unit,
    onClose: () -> Unit,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val startHsv = remember { start.toHsv() }
    var hue by rememberSaveable { mutableFloatStateOf(startHsv[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(startHsv[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(startHsv[2]) }
    var changed by rememberSaveable { mutableStateOf(false) }
    val color = Color.hsv(hue, saturation, brightness)
    val hex = AccentColor.toHex(color)

    val hexField = rememberTextFieldState(initialText = hex)
    // The callbacks can change between recompositions; the gesture code below
    // is started once, so it reads the newest ones through these.
    val latestOnChange by rememberUpdatedState(onChange)
    val latestOnDone by rememberUpdatedState(onDone)
    val latestColor by rememberUpdatedState(color)
    val latestChanged by rememberUpdatedState(changed)

    fun set(h: Float, s: Float, v: Float, fromField: Boolean = false) {
        hue = h.coerceIn(0f, MAX_HUE)
        saturation = s.coerceIn(0f, 1f)
        brightness = v.coerceIn(0f, 1f)
        changed = true
        val picked = Color.hsv(hue, saturation, brightness)
        // Dragging rewrites the hex; typing a hex leaves what you typed alone.
        if (!fromField) hexField.setTextAndPlaceCursorAtEnd(AccentColor.toHex(picked))
        latestOnChange(picked)
    }

    // Typing a full hex ("#3a7bff") moves the square and the bar to it.
    LaunchedEffect(hexField) {
        snapshotFlow { hexField.text.toString() }.collect { text ->
            val typed = AccentColor.parseHex(text) ?: return@collect
            if (AccentColor.toHex(typed) == AccentColor.toHex(latestColor)) return@collect
            val hsv = typed.toHsv()
            set(hsv[0], hsv[1], hsv[2], fromField = true)
        }
    }
    // However the picker closes ("done", another swatch, leaving settings),
    // a colour you made is kept in "your colours".
    DisposableEffect(Unit) {
        onDispose { if (latestChanged) latestOnDone(latestColor) }
    }

    val shape = RoundedCornerShape(DueNorthLayout.PickerCorner)
    Column(
        Modifier
            .padding(top = DueNorthLayout.SubGroupGap)
            .fillMaxWidth()
            .background(colors.wellFill, shape)
            .border(DueNorthLayout.Hairline, colors.swatchEdge, shape)
            .padding(DueNorthLayout.PickerPadding),
        verticalArrangement = Arrangement.spacedBy(DueNorthLayout.PickerGapInside),
    ) {
        Text("CUSTOM COLOUR", style = type.label, color = colors.textSecondary)
        ShadeSquare(hue, saturation, brightness) { s, v -> set(hue, s, v) }
        HueBar(hue) { h -> set(h, saturation, brightness) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.PickerGapInside)) {
            Box(
                Modifier
                    .size(DueNorthLayout.PickerPreview)
                    .background(color, CircleShape)
                    .border(DueNorthLayout.Hairline, colors.swatchEdge, CircleShape),
            )
            Column(Modifier.weight(1f)) {
                Text("hex", style = type.status, color = colors.textSecondary)
                DueNorthTextField(
                    state = hexField,
                    placeholder = "#rrggbb",
                    textStyle = type.itemNameSmall.copy(color = colors.text),
                    inputTransformation = HexOnly,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done,
                    ),
                    onKeyboardAction = { onClose() },
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "hex colour" },
                )
            }
            Box(
                Modifier
                    .heightIn(min = DueNorthLayout.MiniControl)
                    .clickable(role = Role.Button, onClick = onClose)
                    .padding(horizontal = DueNorthLayout.RowInset),
                contentAlignment = Alignment.Center,
            ) {
                Text("done", style = type.switchWord, color = colors.text)
            }
        }
        Text(readabilityNote(color), style = type.status, color = colors.textSecondary)
    }
}

/**
 * What we did to keep small text readable in this colour (see
 * AccentColor.custom): nothing, or a deeper / lighter shade for status lines.
 */
private fun readabilityNote(color: Color): String {
    val accent = AccentColor.custom(color)
    val lightChanged = accent.onLight != accent.color
    val darkChanged = accent.onDark != accent.color
    return when {
        lightChanged && darkChanged -> "status text gets a lighter shade on dark and a deeper one on light, so it stays readable"
        lightChanged -> "reads clearly on dark. on light, status text uses a deeper shade"
        darkChanged -> "reads clearly on light. on dark, status text uses a lighter shade"
        else -> "reads clearly on dark and light"
    }
}

/**
 * Saturation (left → right) and brightness (top → bottom) for the current hue.
 * Press anywhere to jump there, then drag. Dragging here doesn't scroll the list.
 */
@Composable
private fun ShadeSquare(hue: Float, saturation: Float, brightness: Float, onPick: (saturation: Float, brightness: Float) -> Unit) {
    val latestOnPick by rememberUpdatedState(onPick)
    val corner = DueNorthLayout.PickerCorner
    Box(
        Modifier
            .fillMaxWidth()
            .height(DueNorthLayout.PickerPanelHeight)
            .semantics { contentDescription = "shade: drag for lighter, darker, more or less colour" }
            .pointerInput(Unit) {
                // awaitEachGesture: one loop per touch. Consuming each move tells
                // the list behind us not to scroll while you drag the colour.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun pick(at: Offset) = latestOnPick(at.x / size.width, 1f - at.y / size.height)
                    pick(down.position)
                    down.consume()
                    drag(down.id) { change ->
                        pick(change.position)
                        change.consume()
                    }
                }
            }
            .drawBehind {
                val radius = CornerRadius(corner.toPx())
                // White → the pure hue across, then fade to black down: the classic HSV square.
                // (White and black here are the maths of the picker, not theme colours.)
                drawRoundRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))), cornerRadius = radius)
                drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = radius)
                drawThumb(Offset(saturation * size.width, (1f - brightness) * size.height), Color.hsv(hue, saturation, brightness))
            },
    )
}

/** Every hue, left to right. Press anywhere to jump there, then drag. */
@Composable
private fun HueBar(hue: Float, onPick: (Float) -> Unit) {
    val latestOnPick by rememberUpdatedState(onPick)
    Box(
        Modifier
            .fillMaxWidth()
            .height(DueNorthLayout.PickerThumb)
            .semantics { contentDescription = "hue: drag to change the colour" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun pick(at: Offset) = latestOnPick(at.x / size.width * MAX_HUE)
                    pick(down.position)
                    down.consume()
                    drag(down.id) { change ->
                        pick(change.position)
                        change.consume()
                    }
                }
            }
            .drawBehind {
                val barHeight = DueNorthLayout.PickerHueHeight.toPx()
                val top = (size.height - barHeight) / 2
                drawRoundRect(
                    Brush.horizontalGradient(HueStops),
                    topLeft = Offset(0f, top),
                    size = size.copy(height = barHeight),
                    cornerRadius = CornerRadius(barHeight / 2),
                )
                drawThumb(Offset(hue / MAX_HUE * size.width, size.height / 2), Color.hsv(hue, 1f, 1f))
            },
    )
}

/** A thumb filled with the colour under it: a white ring with a faint dark edge, readable on any colour. */
private fun DrawScope.drawThumb(center: Offset, fill: Color) {
    val radius = DueNorthLayout.PickerThumb.toPx() / 2
    val stroke = DueNorthLayout.PickerThumbStroke.toPx()
    drawCircle(fill, radius, center)
    drawCircle(Color.White, radius - stroke / 2, center, style = Stroke(stroke))
    drawCircle(Color.Black.copy(alpha = THUMB_EDGE_ALPHA), radius + stroke / 2, center, style = Stroke(stroke / 2))
}

private const val THUMB_EDGE_ALPHA = 0.35f

/** The hex field takes "#" and up to six hex digits; anything else is ignored. */
private object HexOnly : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val cleaned = buildString {
            append('#')
            asCharSequence().filter { it.lowercaseChar() in "0123456789abcdef" }.take(6).forEach { append(it.lowercaseChar()) }
        }
        if (cleaned != asCharSequence().toString()) replace(0, length, cleaned)
    }
}

/** [Color] → hue (0–360), saturation (0–1), brightness (0–1). The inverse of Color.hsv. */
internal fun Color.toHsv(): FloatArray {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == red -> 60f * (((green - blue) / delta).mod(6f))
        max == green -> 60f * ((blue - red) / delta + 2f)
        else -> 60f * ((red - green) / delta + 4f)
    }
    val saturation = if (max == 0f) 0f else delta / max
    return floatArrayOf(hue.coerceIn(0f, MAX_HUE), saturation, max)
}
