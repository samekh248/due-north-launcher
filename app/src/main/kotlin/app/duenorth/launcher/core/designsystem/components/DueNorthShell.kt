package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthColors
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons

/**
 * What the shell shows for the current screen. Each destination describes
 * itself with one of these (see navigation/ShellChromeFor.kt).
 */
@Immutable
data class ShellChrome(
    val title: String,
    /** Settings uses the 72sp title; home uses 88sp. */
    val compactTitle: Boolean = false,
    /** The faint giant word behind the title. null hides it. */
    val ghostWord: String? = null,
    /** 0 = home, 1 = one level in, 2 = two levels in. Drives the title parallax. */
    val depth: Int = 0,
    /** Arrow points right (→ all apps) or left (← back). */
    val arrowPointsBack: Boolean = false,
    val arrowLabel: String,
)

/*
 * The shell is every screen's frame (spec "Layers"):
 *
 *   ┌──────────────────────────────┐  ← raised screen (bevel on edges)
 *   │ ░ well: frosted, edge to edge│
 *   │ title          (ghost word)  │
 *   │                         (→)  │  ← circled arrow
 *   │ [ screen content ]           │  ← NavDisplay renders here
 *   └───────╲______________╱───────┘  ← only the bottom edge slopes
 *        ⌕                  ⚙         ← flat bottom buttons
 *
 * It stays put while screens change inside it, so the title, ghost word and
 * arrow can animate between states instead of being torn down and rebuilt.
 */
@Composable
fun DueNorthShell(
    chrome: ShellChrome,
    onArrowClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = DueNorthTheme.colors

    Box(modifier.fillMaxSize().background(colors.background)) {
        GlowBackdrop(Modifier.fillMaxSize())

        Column(Modifier.fillMaxSize().screenBevel(colors)) {
            Well(Modifier.weight(1f).fillMaxWidth()) {
                chrome.ghostWord?.let { GhostWord(it, chrome.depth) }

                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                    ShellTitle(chrome)
                    Box(Modifier.fillMaxWidth().padding(end = 14.dp), contentAlignment = Alignment.CenterEnd) {
                        CircledArrowButton(
                            pointsBack = chrome.arrowPointsBack,
                            contentDescription = chrome.arrowLabel,
                            onClick = onArrowClick,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        ScaledText(content)
                    }
                }
            }
            BottomBar(onSearchClick = onSearchClick, onSettingsClick = onSettingsClick)
        }
    }
}

/** The big lowercase title. Slides left 60dp per level of depth (parallax) and cross-fades its text. */
@Composable
private fun ShellTitle(chrome: ShellChrome) {
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    val offsetX by animateDpAsState(
        targetValue = -DueNorthMotion.ParallaxStep * chrome.depth,
        animationSpec = if (fullMotion) tween(DueNorthMotion.PARALLAX_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "titleParallax",
    )
    AnimatedContent(
        targetState = chrome.title to chrome.compactTitle,
        transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
        label = "title",
        modifier = Modifier.offset(x = offsetX),
    ) { (title, compact) ->
        Text(
            text = title,
            style = if (compact) type.titleSmall else type.title,
            color = DueNorthTheme.colors.text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible, // Metro-style: a long title may run off the edge
            modifier = Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .padding(start = 22.dp, top = 8.dp)
                .semantics { heading() },
        )
    }
}

/** The faint giant word (day of week, or settings section) behind the title. */
@Composable
private fun GhostWord(word: String, depth: Int) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    // Moves at half the title's speed: the difference reads as depth.
    val offsetX by animateDpAsState(
        targetValue = -(DueNorthMotion.ParallaxStep / 2) * depth,
        animationSpec = if (fullMotion) tween(DueNorthMotion.PARALLAX_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "ghostParallax",
    )
    AnimatedContent(
        targetState = word,
        transitionSpec = { fadeIn(tween(DueNorthMotion.PARALLAX_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
        label = "ghostWord",
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .offset(x = offsetX, y = 70.dp),
    ) { text ->
        Text(
            text = text,
            style = DueNorthTheme.type.ghost,
            color = DueNorthTheme.colors.ghost,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier.wrapContentWidth(align = Alignment.End, unbounded = true).padding(start = 120.dp),
        )
    }
}

/**
 * The frosted, edge-to-edge well. Flat top (it starts above the status bar,
 * so there's no top transition), soft sloped bottom edge with a 1px lip.
 *
 * TODO(step 3): true backdrop blur (blur 26). Over the already-soft glows a
 * translucent fill reads almost the same, so the skeleton skips the cost.
 */
@Composable
private fun Well(modifier: Modifier, content: @Composable () -> Unit) {
    val colors = DueNorthTheme.colors
    val shape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
    Box(
        modifier
            .clip(shape)
            .background(colors.wellFill)
            // Bottom-edge highlight: light catching the slope (spec: inset 0 -10 16 -12).
            .innerShadow(shape, Shadow(radius = 14.dp, color = colors.wellLip, offset = DpOffset(0.dp, (-8).dp)))
            // The 1px lip: a border that is only visible near the bottom.
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(0.85f to Color.Transparent, 1f to colors.wellLip),
                shape = shape,
            ),
    ) { content() }
}

/** The "raised screen": highlight on the top-left edges, shadow on the bottom-right. */
private fun Modifier.screenBevel(colors: DueNorthColors): Modifier =
    this
        .innerShadow(RectangleShape, Shadow(radius = 8.dp, color = colors.bevelHighlight, offset = DpOffset(4.dp, 4.dp)))
        .innerShadow(RectangleShape, Shadow(radius = 10.dp, color = colors.bevelShadow, offset = DpOffset((-4).dp, (-4).dp)))

/** Flat search + settings buttons under the well. No shadow, 60dp tap targets. */
@Composable
private fun BottomBar(onSearchClick: () -> Unit, onSettingsClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        BottomButton(onClick = onSearchClick) { LineIcon(DueNorthIcons.Search, contentDescription = "search apps") }
        BottomButton(onClick = onSettingsClick) { LineIcon(DueNorthIcons.Settings, contentDescription = "settings") }
    }
}

@Composable
private fun BottomButton(onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier.size(60.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/**
 * Applies settings › accessibility › text size to the content area only
 * (spec: "text size rescales the list"). It multiplies the system font scale,
 * so the user's Android-wide font size is still respected.
 */
@Composable
private fun ScaledText(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scale = DueNorthTheme.textScale
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * scale),
        content = content,
    )
}
