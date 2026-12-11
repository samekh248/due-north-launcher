package app.duenorth.launcher.core.designsystem.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.ModeLayout
import app.duenorth.launcher.core.designsystem.ModeMotion
import app.duenorth.launcher.data.settings.Hand
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What the shell needs to show your modes: their names (in picker order),
 * which one you're in, and what to do when you pick one. Built in
 * DueNorthApp from settings; null on screens that don't show the dots.
 */
@Immutable
data class ModeSwitcher(
    val names: List<String>,
    /** One accent line per mode for the picker ("5 rows · lime"). */
    val summaries: List<String>,
    val active: Int,
    val onPick: (Int) -> Unit,
    /** "edit modes" at the bottom of the picker: settings › modes. */
    val onEdit: () -> Unit,
)

/*
 * Modes on screen, start to finish:
 *
 *   ●  ○  ○        tap the dots
 *     │
 *     ▼            the dots unfold into the picker: each row grows out of
 *   everyday       them, top row first (ModeMotion.PICKER_OPEN_MS), while
 *   workout        home slips behind the same acrylic as quick access
 *   music
 *     │
 *     ▼            pick one: the picker folds back into the dots, the rows
 *   ○  ●  ○        swap (DueNorthApp) and the mode's name shows under the
 *    WORKOUT       dots for a moment (ModeMotion.NAME_FLASH_MS)
 */

/** Whether the picker is open, and how far it has unfolded (0 = dots, 1 = full list). */
@Stable
class ModePickerState {
    var open by mutableStateOf(false)
        internal set

    /** 0 → 1 as the dots unfold into the list. Also drives home's acrylic. */
    val progress = Animatable(0f)

    /** Drawn while open or still folding away. */
    val visible: Boolean get() = open || progress.value > 0f
}

@Composable
fun rememberModePickerState(): ModePickerState = remember { ModePickerState() }

/**
 * Where the dots' centre line sits, in px from the top of the screen: just
 * under the camera cutout, so they never hide behind it, and above your
 * scrolling text. Android tells us the cutout's exact rectangle.
 */
@Composable
private fun rememberDotsCenterY(): Float {
    val view = LocalView.current
    val density = LocalDensity.current
    // Reading the cutout inset here means we're asked again if it changes (rotation).
    val cutoutInset = WindowInsets.displayCutout.getTop(density)
    return remember(cutoutInset, view, density) {
        val rect = view.rootWindowInsets?.displayCutout?.boundingRectTop
        with(density) {
            if (rect != null && !rect.isEmpty) rect.bottom + ModeLayout.BelowCutout.toPx() else ModeLayout.FallbackTop.toPx()
        }
    }
}

/**
 * One translucent dot per mode, centred at the top of the screen. Yours is
 * filled; tap anywhere on them to open the picker. After a switch, the new
 * mode's name shows under them for a moment, then fades.
 */
@Composable
internal fun ModeDots(switcher: ModeSwitcher, picker: ModePickerState, onOpen: () -> Unit) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val density = LocalDensity.current
    val centerY = rememberDotsCenterY()
    val activeName = switcher.names.getOrNull(switcher.active).orEmpty()

    // The name flash: skipped on first show, so it only appears after a switch.
    var flash by remember { mutableStateOf<String?>(null) }
    var seen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activeName) {
        val before = seen
        seen = activeName
        if (before == null || before == activeName) return@LaunchedEffect
        flash = activeName
        delay(ModeMotion.NAME_FLASH_MS)
        flash = null
    }

    // Dots always read left to right, even when right-handed mode mirrors the layout.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier
                .fillMaxWidth()
                // Place our top so the dots' centre lands on centerY (we sit at the screen's top).
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val top = (centerY - ModeLayout.TapHeight.toPx() / 2).toInt()
                    layout(placeable.width, placeable.height) { placeable.place(0, top) }
                }
                // The dots fade as they unfold into the picker (it draws them as rows).
                .graphicsLayer { alpha = 1f - picker.progress.value },
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(ModeLayout.DotGap),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .height(ModeLayout.TapHeight)
                    .clip(RoundedCornerShape(ModeLayout.TapHeight / 2))
                    .clickable(role = Role.Button, onClickLabel = "switch mode", onClick = onOpen)
                    .semantics {
                        contentDescription = "$activeName mode"
                        stateDescription = "${switcher.active + 1} of ${switcher.names.size} modes"
                    }
                    .padding(horizontal = ModeLayout.TapPadding),
            ) {
                switcher.names.indices.forEach { index ->
                    // Each dot fades between filled and outlined, so the fill seems to move across.
                    val fill by animateFloatAsState(
                        if (index == switcher.active) 1f else 0f,
                        tween(DueNorthMotion.THEME_CHANGE_MS),
                        label = "modeDot",
                    )
                    val dot = if (index == switcher.active) ModeLayout.ActiveDot else ModeLayout.Dot
                    Canvas(Modifier.size(dot)) {
                        val stroke = with(density) { ModeLayout.DotStroke.toPx() }
                        val radius = size.minDimension / 2
                        drawCircle(colors.text.copy(alpha = ModeMotion.ACTIVE_DOT_ALPHA * fill), radius)
                        drawCircle(
                            colors.text.copy(alpha = ModeMotion.DOT_ALPHA * (1f - fill)),
                            radius - stroke / 2,
                            style = Stroke(stroke),
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = flash != null,
                enter = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)),
                exit = fadeOut(tween(DueNorthMotion.THEME_CHANGE_MS)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = ModeLayout.TapHeight / 2 + ModeLayout.NameGap),
            ) {
                // Small caps labels are the one place capitals are allowed.
                Text(seen.orEmpty().uppercase(), style = type.label, color = colors.text.copy(alpha = 0.8f))
            }
        }
    }
}

/**
 * The picker the dots unfold into. Drawn over home (which sits behind
 * acrylic while it's open). Tap a mode to switch, "edit modes" for
 * settings › modes, or tap anywhere else / Back to fold it away.
 */
@Composable
internal fun ModePickerOverlay(switcher: ModeSwitcher, picker: ModePickerState, hand: Hand, onClose: () -> Unit) {
    if (!picker.visible) return
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val haptics = LocalHapticFeedback.current
    val fullMotion = DueNorthTheme.motion.fullMotion
    val dotsY = rememberDotsCenterY()
    val count = switcher.names.size
    // The overall progress runs linearly; each row eases on its own slice of it.
    val totalMs = ModeMotion.PICKER_OPEN_MS + ModeMotion.PICKER_STAGGER_MS * count

    BackHandler(enabled = picker.open, onBack = onClose)

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { onClose() } } // tap outside the rows: close
            .graphicsLayer { alpha = if (fullMotion) 1f else picker.progress.value }
            // A tint over home's acrylic, fading up as the list unfolds. Solid in high contrast.
            .drawBehind {
                val sheet = if (colors.solidSurfaces) ModeMotion.SOLID_SHEET_ALPHA else ModeMotion.SHEET_ALPHA
                drawRect(colors.wellFill, alpha = sheet * picker.progress.value)
            },
    ) {
        Column(
            verticalArrangement = if (hand.oneHanded) Arrangement.spacedBy(ModeLayout.PickerRowGap, Alignment.Bottom) else Arrangement.spacedBy(ModeLayout.PickerRowGap),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = with(LocalDensity.current) { dotsY.toDp() } + ModeLayout.PickerTop)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(
                    horizontal = DueNorthLayout.ContentPadding - ModeLayout.PickerRowPadding,
                    vertical = DueNorthLayout.ContentPaddingBottom,
                ),
        ) {
            switcher.names.forEachIndexed { index, name ->
                val active = index == switcher.active
                var rowCenterY by remember { mutableFloatStateOf(dotsY) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowCenterY = it.positionInWindow().y + it.size.height / 2f }
                        .graphicsLayer {
                            // Grow out of the dots: start at their line, small and clear; land in place.
                            val elapsed = picker.progress.value * totalMs - index * ModeMotion.PICKER_STAGGER_MS
                            val t = DueNorthMotion.EaseOutExpo.transform((elapsed / ModeMotion.PICKER_OPEN_MS).coerceIn(0f, 1f))
                            alpha = t
                            if (fullMotion) {
                                translationY = (dotsY - rowCenterY) * (1f - t)
                                val scale = 0.6f + 0.4f * t
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            }
                        }
                        .clip(RoundedCornerShape(ModeLayout.PickerRowRadius))
                        .then(
                            if (active) {
                                Modifier
                                    .background(colors.text.copy(alpha = ModeMotion.PICKED_FILL_ALPHA))
                                    .border(ModeLayout.PickerEdge, colors.text.copy(alpha = ModeMotion.PICKED_EDGE_ALPHA), RoundedCornerShape(ModeLayout.PickerRowRadius))
                            } else {
                                Modifier
                            },
                        )
                        .clickable(role = Role.Button, onClickLabel = "switch to $name") {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            switcher.onPick(index)
                            onClose()
                        }
                        .padding(horizontal = ModeLayout.PickerRowPadding, vertical = ModeLayout.PickerRowPadding / 2),
                ) {
                    Text(name.ifBlank { "unnamed" }, style = type.modeName, color = colors.text)
                    switcher.summaries.getOrNull(index)?.takeIf { it.isNotEmpty() }?.let {
                        Text(it, style = type.status, color = colors.accentText)
                    }
                }
            }
            Spacer(Modifier.height(ModeLayout.PickerRowGap * 3))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = picker.progress.value }
                    .clip(RoundedCornerShape(ModeLayout.PickerRowRadius))
                    .clickable(role = Role.Button) {
                        onClose()
                        switcher.onEdit()
                    }
                    .padding(ModeLayout.PickerRowPadding),
            ) {
                Text("edit modes", style = type.itemNameSmall, color = colors.textSecondary)
            }
        }
    }
}

/** Opens and closes the picker with its unfold / fold animation. */
@Composable
internal fun rememberModePickerActions(picker: ModePickerState, count: Int): Pair<() -> Unit, () -> Unit> {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val fullMotion = DueNorthTheme.motion.fullMotion
    val openMs = if (fullMotion) ModeMotion.PICKER_OPEN_MS + ModeMotion.PICKER_STAGGER_MS * count else DueNorthMotion.CROSSFADE_MS
    val closeMs = if (fullMotion) ModeMotion.PICKER_CLOSE_MS else DueNorthMotion.CROSSFADE_MS
    val open = {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        picker.open = true
        scope.launch { picker.progress.animateTo(1f, tween(openMs, easing = LinearEasing)) }
        Unit
    }
    val close = {
        picker.open = false
        scope.launch { picker.progress.animateTo(0f, tween(closeMs, easing = LinearEasing)) }
        Unit
    }
    return open to close
}
