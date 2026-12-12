package app.duenorth.launcher.feature.timer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.TimerDigitLight
import app.duenorth.launcher.core.designsystem.TimerLayout
import app.duenorth.launcher.core.designsystem.TimerMotion
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.components.acrylicSheet
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.limeOf
import app.duenorth.launcher.data.timer.TimerScreen

/**
 * The timer's screens, drawn over the whole launcher (arrow and all) when
 * you open the timer from home. Not a route in the back stack: the timer
 * belongs to home, and this way it covers everything and Back simply puts
 * it away. A running timer keeps running when you close it.
 *
 *   closed ──tap widget──▶ setup ──start──▶ clock
 *     ▲                      │               │
 *     └──── back or × ───────┴───────────────┘
 *
 * Opening: a short rise and fade (reduce motion: a cross-fade).
 *
 * Behind it, home goes to acrylic exactly like quick access does: blurred
 * (DueNorthApp) with the same glass tint and grain on top (acrylicSheet),
 * so your mode's glow (the green in workout) shows through. The sheet runs
 * edge to edge, under the status and navigation bars; only the content keeps
 * clear of them (and of the camera cutout).
 */
@Composable
fun WorkoutTimerOverlay(
    /** 0 → 1 as the timer opens: how much of the acrylic sheet to draw (home is blurred to match, in DueNorthApp). */
    frost: () -> Float,
) {
    val timer = appContainer().workoutTimer
    val screen by timer.screen.collectAsStateWithLifecycle()
    val prefs by timer.prefs.collectAsStateWithLifecycle()
    val fullMotion = DueNorthTheme.motion.fullMotion

    BackHandler(enabled = screen != TimerScreen.Closed) { timer.close() }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            val enter = fadeIn(tween(TimerMotion.OPEN_MS))
            val grow = if (fullMotion && initialState == TimerScreen.Closed) scaleIn(tween(TimerMotion.OPEN_MS), initialScale = TimerMotion.OPEN_START_SCALE) else null
            (if (grow != null) enter + grow else enter) togetherWith fadeOut(tween(TimerMotion.CLOSE_MS))
        },
        label = "timerScreen",
    ) { shown ->
        if (shown == TimerScreen.Closed) return@AnimatedContent
        Box(
            Modifier
                .fillMaxSize()
                .acrylicSheet(frost)
                // Touches stop here: nothing behind the timer reacts while it's open.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            // The clock draws its glow across the whole sheet, so it gets the insets to keep its words clear of.
            when (shown) {
                TimerScreen.Setup -> Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { TimerSetupScreen(timer, prefs) }
                TimerScreen.Clock -> if (prefs.run != null) {
                    TimerClockScreen(timer, prefs)
                } else {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { TimerSetupScreen(timer, prefs) }
                }
                TimerScreen.Closed -> Unit
            }
        }
    }
}

/** A rounded pill: start, again, close, end, resume. [strong] = the main choice (a firmer edge). */
@Composable
internal fun PillButton(text: String, onClick: () -> Unit, strong: Boolean, modifier: Modifier = Modifier, filled: Boolean = false) {
    val colors = DueNorthTheme.colors
    val shape = RoundedCornerShape(TimerLayout.PillHeight / 2)
    Box(
        modifier
            .height(TimerLayout.PillHeight)
            .clip(shape)
            .then(
                // filled: setup's start, solid lime. Otherwise an outline.
                if (filled) {
                    Modifier.background(limeOf(colors.accent))
                } else {
                    Modifier.border(
                        if (strong) TimerLayout.PillStroke else TimerLayout.PillStrokeSoft,
                        if (strong) colors.text else colors.text.copy(alpha = TimerMotion.SOFT_EDGE_ALPHA),
                        shape,
                    )
                },
            )
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DueNorthTheme.type.timerWord, color = if (filled) TimerDigitLight.OnLime else colors.text)
    }
}

/** The × in the top corner. */
@Composable
internal fun CloseButton(onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(TimerLayout.CloseButton)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(DueNorthIcons.Close, contentDescription = null, size = TimerLayout.CloseGlyph, tint = DueNorthTheme.colors.text)
    }
}
