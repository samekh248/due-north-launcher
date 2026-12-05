package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthColors
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** Which buttons sit under the well. */
enum class BottomBar {
    /** ⌕ search apps + ⚙ settings. */
    Home,
    /** ⌕ search settings only (mockup R7Settings). */
    Settings,
}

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
    /** The 30sp secondary word under the title ("apps", "look"). null hides it. */
    val section: String? = null,
    /** How many 60dp steps the title has slid left (panorama parallax). */
    val parallax: Int = 0,
    /** Arrow points right (→ all apps) or left (← back). */
    val arrowPointsBack: Boolean = false,
    val arrowLabel: String,
    val bottomBar: BottomBar = BottomBar.Home,
)

/*
 * The shell is every screen's frame (spec "Layers"):
 *
 *   ┌──────────────────────────────┐  ← raised screen (bevel on edges)
 *   │ ░ well: frosted, edge to edge│  ← real blur of the glows (or your photo) behind it
 *   │ title          (ghost word)  │
 *   │ section                 (→)  │  ← circled arrow
 *   │ [ screen content ]           │  ← NavDisplay renders here
 *   └──────────────────────────────┘  ← soft highlight + 1px lip on the bottom edge
 *   ░    ⌕                  ⚙    ░    ← flat bottom buttons, on the same glass
 *
 * It stays put while screens change inside it, so the title, ghost word,
 * section and arrow animate between states instead of being rebuilt.
 */
@Composable
fun DueNorthShell(
    chrome: ShellChrome,
    backgroundImage: ImageBitmap?,
    onArrowClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = DueNorthTheme.colors
    // Connects the glows (source) with the glass (effect) that blurs them.
    val hazeState = rememberHazeState()

    Box(modifier.fillMaxSize().background(colors.background)) {
        GlowBackdrop(backgroundImage, Modifier.fillMaxSize().hazeSource(hazeState))

        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                GlassWell(hazeState, Modifier.matchParentSize())
                chrome.ghostWord?.let { GhostWord(it, chrome.parallax) }
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                    ShellTitle(chrome)
                    SectionWord(chrome.section)
                    CircledArrowButton(
                        pointsBack = chrome.arrowPointsBack,
                        contentDescription = chrome.arrowLabel,
                        onClick = onArrowClick,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            // The 60dp tap target is centred on the 50dp circle.
                            .offset(
                                x = -(DueNorthLayout.ArrowEnd - tapSlack()),
                                y = DueNorthLayout.ArrowTop - tapSlack(),
                            ),
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(top = DueNorthLayout.ContentTop)
                            .fadingEdges(top = DueNorthLayout.EdgeFade, bottom = DueNorthLayout.EdgeFade),
                    ) {
                        ScaledText(content)
                    }
                }
            }
            // The strip under the well is glass too (down to the screen's bottom edge).
            Box(Modifier.fillMaxWidth()) {
                GlassBase(hazeState, Modifier.matchParentSize())
                Column {
                    Spacer(Modifier.height(DueNorthLayout.WellGap))
                    BottomButtons(chrome.bottomBar, onSearchClick = onSearchClick, onSettingsClick = onSettingsClick)
                }
            }
        }

        // The "raised screen": highlight on the top-left edges, shadow on the bottom-right.
        Box(Modifier.matchParentSize().screenBevel(colors))
    }
}

/** Half the difference between the tap target and the visible circle. */
private fun tapSlack(): Dp = (DueNorthLayout.TapTarget - DueNorthLayout.ArrowCircle) / 2

/**
 * The big lowercase title. Slides left 60dp per section (panorama parallax,
 * 550 ms) and cross-fades when its text changes ("due north" ↔ "settings").
 */
@Composable
private fun ShellTitle(chrome: ShellChrome) {
    val type = DueNorthTheme.type
    val fullMotion = DueNorthTheme.motion.fullMotion
    val offsetX by animateDpAsState(
        targetValue = -DueNorthMotion.ParallaxStep * chrome.parallax,
        animationSpec = if (fullMotion) tween(DueNorthMotion.PARALLAX_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "titleParallax",
    )
    AnimatedContent(
        targetState = chrome.title to chrome.compactTitle,
        transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
        label = "title",
        modifier = Modifier
            .padding(start = DueNorthLayout.TitleStart, top = DueNorthLayout.TitleTop)
            // graphicsLayer moves it at draw time: no re-layout on every animation frame.
            .graphicsLayer { translationX = offsetX.toPx() },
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
                .semantics { heading() },
        )
    }
}

/** The 30sp secondary word under the title. Rises in / falls away as it changes. */
@Composable
private fun SectionWord(section: String?) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    AnimatedContent(
        targetState = section,
        transitionSpec = {
            if (fullMotion) {
                (fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) + slideInVertically(tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo)) { it / 2 }) togetherWith
                    (fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) + slideOutVertically(tween(DueNorthMotion.FADE_OUT_MS)) { -it / 3 })
            } else {
                fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
            }
        },
        label = "section",
        modifier = Modifier.padding(start = DueNorthLayout.SectionStart, top = DueNorthLayout.SectionTop),
    ) { word ->
        if (word != null) {
            Text(word, style = DueNorthTheme.type.section, color = DueNorthTheme.colors.textSecondary, maxLines = 1)
        }
    }
}

/** The faint giant word (day of week, or settings section) behind the title. */
@Composable
private fun GhostWord(word: String, parallax: Int) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    // Moves at half the title's speed: the difference reads as depth.
    val offsetX by animateDpAsState(
        targetValue = -(DueNorthMotion.ParallaxStep / 2) * parallax,
        animationSpec = if (fullMotion) tween(DueNorthMotion.PARALLAX_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "ghostParallax",
    )
    AnimatedContent(
        targetState = word,
        transitionSpec = { fadeIn(tween(DueNorthMotion.PARALLAX_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
        label = "ghostWord",
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = DueNorthLayout.GhostStart, top = DueNorthLayout.GhostTop)
            .graphicsLayer { translationX = offsetX.toPx() },
    ) { text ->
        Text(
            text = text,
            style = DueNorthTheme.type.ghost,
            color = DueNorthTheme.colors.ghost,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true),
        )
    }
}

/**
 * Fades content out near its top and bottom edges, so rows dissolve as they
 * scroll under the title or off the glass instead of being sliced off.
 * Draws the content into its own layer, then multiplies it by a gradient mask.
 */
private fun Modifier.fadingEdges(top: Dp, bottom: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val h = size.height
            if (h <= 0f) return@drawWithContent
            val topStop = (top.toPx() / h).coerceIn(0f, 0.5f)
            val bottomStop = 1f - (bottom.toPx() / h).coerceIn(0f, 0.5f)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    topStop to Color.Black,
                    bottomStop to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }

/** Raised-screen bevel (spec: inset 4/4/8 highlight + inset −4/−4/10 shadow). */
private fun Modifier.screenBevel(colors: DueNorthColors): Modifier =
    this
        .innerShadow(RectangleShape, Shadow(radius = 8.dp, color = colors.bevelHighlight, offset = DpOffset(4.dp, 4.dp)))
        .innerShadow(RectangleShape, Shadow(radius = 10.dp, color = colors.bevelShadow, offset = DpOffset((-4).dp, (-4).dp)))

/**
 * Flat buttons under the well: no shadow, 60dp tap targets, 40dp apart,
 * centred. On settings the gear folds away and only search remains.
 */
@Composable
private fun BottomButtons(mode: BottomBar, onSearchClick: () -> Unit, onSettingsClick: () -> Unit) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val searchLabel = if (mode == BottomBar.Settings) "search settings" else "search apps"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .height(DueNorthLayout.BottomBarHeight),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomButton(onClick = onSearchClick, label = searchLabel) {
            LineIcon(DueNorthIcons.SearchBold, contentDescription = null, size = DueNorthLayout.BottomGlyph)
        }
        AnimatedVisibility(
            visible = mode == BottomBar.Home,
            enter = if (fullMotion) fadeIn() + expandHorizontally(expandFrom = Alignment.Start) else fadeIn(),
            exit = if (fullMotion) fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.Start) else fadeOut(),
        ) {
            Row {
                Spacer(Modifier.size(DueNorthLayout.BottomButtonGap))
                BottomButton(onClick = onSettingsClick, label = "settings") {
                    LineIcon(DueNorthIcons.SettingsBold, contentDescription = null, size = DueNorthLayout.BottomGlyph)
                }
            }
        }
    }
}

@Composable
private fun BottomButton(onClick: () -> Unit, label: String, icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(DueNorthLayout.TapTarget)
            .clip(CircleShape)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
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
