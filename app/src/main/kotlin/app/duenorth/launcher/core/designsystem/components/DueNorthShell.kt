package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.data.settings.Hand
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.core.designsystem.LocalReveal
import app.duenorth.launcher.core.designsystem.RevealState
import app.duenorth.launcher.core.designsystem.revealSource
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * What the shell shows for the current screen. Each destination describes
 * itself with one of these (see navigation/ShellChromeFor.kt).
 */
@Immutable
data class ShellChrome(
    /** The big lowercase title. null shows none (home: the ghost day word is enough). */
    val title: String?,
    /** Settings uses the 72sp title; home uses 88sp. */
    val compactTitle: Boolean = false,
    /** The faint giant word behind the title. null hides it. */
    val ghostWord: String? = null,
    /** Your own words gliding across the top, above the ghost word (home only). null hides it. */
    val marquee: String? = null,
    /** The ghost word drifts slowly sideways and back (now playing). Ambient motion only. */
    val ghostDrift: Boolean = false,
    /** The 30sp secondary word under the title ("apps", "look"). null hides it. */
    val section: String? = null,
    /** How many 60dp steps the title has slid left (panorama parallax). */
    val parallax: Int = 0,
    /** Arrow points right (→ all apps) or left (← back). */
    val arrowPointsBack: Boolean = false,
    val arrowLabel: String,
)

/*
 * The shell is every screen's frame (spec "Layers"):
 *
 *   ┌──────────────────────────────┐  ← raised screen (bevel on edges)
 *   │ ░ well: frosted, edge to edge│  ← real blur of the glows (or your photo) behind it
 *   │ ‹‹ your scrolling text ‹‹‹‹‹ │  ← home only, if you set some (Marquee)
 *   │ title          (ghost word)  │
 *   │ section                 (→)  │  ← circled arrow
 *   │ [ screen content ]           │  ← NavDisplay renders here, down to
 *   │                              │     the gesture bar (no bottom bar)
 *   └──────────────────────────────┘
 *
 * It stays put while screens change inside it, so the title, ghost word,
 * section and arrow animate between states instead of being rebuilt.
 */
@Composable
fun DueNorthShell(
    chrome: ShellChrome,
    backgroundImage: ImageBitmap?,
    onArrowClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = DueNorthTheme.colors
    val hand = DueNorthTheme.hand
    // Connects the glows (source) with the glass (effect) that blurs them.
    val hazeState = rememberHazeState()
    // The reveal light under your finger: neutral text colour, still with reduce motion, off in high contrast.
    val fullMotion = DueNorthTheme.motion.fullMotion
    val reveal = remember(colors.text, fullMotion, colors.solidSurfaces) {
        RevealState(color = colors.text, followFinger = fullMotion, enabled = !colors.solidSurfaces)
    }

    // Right-handed mode mirrors the layout by switching to right-to-left
    // layout direction: every Row, padding(start) and Alignment.Start flips,
    // so rows hug the right edge without a single screen knowing about it.
    // (The English text itself still reads left to right.)
    val ambient = LocalLayoutDirection.current
    val direction = when {
        hand != Hand.Right -> ambient
        ambient == LayoutDirection.Ltr -> LayoutDirection.Rtl
        else -> LayoutDirection.Ltr
    }

    // One-handed: keep the bottom strip free for the arrow, plus a gap above it,
    // so the last row never crowds it.
    val arrowZone = if (hand.oneHanded) {
        DueNorthLayout.ArrowBottom + DueNorthLayout.ArrowCircle + DueNorthLayout.ArrowGap
    } else {
        0.dp
    }
    // When the keyboard is up, the arrow hides behind it but a search field in
    // the bottom strip rides up on top of it, so the list must stop above the field.
    val stripZone = if (hand.oneHanded) DueNorthLayout.TapTarget + DueNorthLayout.ArrowGap else 0.dp
    val bottomStrip = remember { BottomStripState() }

    Box(modifier.fillMaxSize().background(colors.background)) {
        GlowBackdrop(backgroundImage, Modifier.fillMaxSize().hazeSource(hazeState))

        // The frosted well covers the whole screen, edge to edge.
        GlassWell(hazeState, Modifier.matchParentSize())
        CompositionLocalProvider(LocalLayoutDirection provides direction, LocalReveal provides reveal) {
            Marquee(chrome.marquee)
            chrome.ghostWord?.let { GhostWord(it, chrome.parallax, chrome.ghostDrift) }
            // revealSource: watches touches here so rows can light up near your finger (RevealLight.kt).
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).revealSource(reveal)) {
                ShellTitle(chrome)
                SectionWord(chrome.section)
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = DueNorthLayout.ContentTop)
                        // Bottom padding = the larger of (gesture bar + arrow strip) and
                        // (keyboard + bottom strip), so nothing ever hides behind either.
                        .windowInsetsPadding(
                            WindowInsets.navigationBars
                                .add(WindowInsets(bottom = arrowZone))
                                .union(WindowInsets.ime.add(WindowInsets(bottom = stripZone))),
                        )
                        .fadingEdges(top = DueNorthLayout.EdgeFade, bottom = DueNorthLayout.EdgeFade),
                ) {
                    CompositionLocalProvider(LocalBottomStrip provides bottomStrip) {
                        ScaledText(content)
                    }
                }
                if (hand.oneHanded) {
                    bottomStrip.content?.let { stripContent ->
                        BottomStripSlot(hand) { ScaledText(stripContent) }
                    }
                }
                CircledArrowButton(
                    pointsBack = chrome.arrowPointsBack,
                    contentDescription = chrome.arrowLabel,
                    onClick = onArrowClick,
                    modifier = Modifier.arrowPosition(hand, WindowInsets.navigationBars),
                )
            }
        }

        // The "raised screen": highlight on the top-left edges, shadow on the bottom-right.
        Box(Modifier.matchParentSize().screenBevel(colors))
    }
}

/**
 * Where the circled arrow sits. "Absolute" alignment and offsets ignore the
 * mirrored layout direction, so "right" always means the screen's right.
 *
 *   off   → top right, beside the section word (mockup)
 *   right → bottom right, under your right thumb
 *   left  → bottom left, under your left thumb
 */
private fun Modifier.arrowPosition(hand: Hand, navigationBars: WindowInsets): Modifier {
    // The 60dp tap target is centred on the 50dp circle.
    val side = DueNorthLayout.ArrowEnd - tapSlack()
    return when (hand) {
        Hand.Both -> this
            .fillMaxSize()
            .wrapContentSize(AbsoluteAlignment.TopRight)
            .absoluteOffset(x = -side, y = DueNorthLayout.ArrowTop - tapSlack())
        Hand.Right -> this
            .bottomArrowInsets(navigationBars)
            .wrapContentSize(AbsoluteAlignment.BottomRight)
            .absoluteOffset(x = -side, y = -(DueNorthLayout.ArrowBottom - tapSlack()))
        Hand.Left -> this
            .bottomArrowInsets(navigationBars)
            .wrapContentSize(AbsoluteAlignment.BottomLeft)
            .absoluteOffset(x = side, y = -(DueNorthLayout.ArrowBottom - tapSlack()))
    }
}

/** Fills the shell and stops above the gesture bar, so the arrow can align to its bottom. */
private fun Modifier.bottomArrowInsets(navigationBars: WindowInsets): Modifier =
    fillMaxSize().windowInsetsPadding(navigationBars)

/**
 * The one-handed bottom strip: a 60dp-tall lane level with the arrow, from the
 * screen edge to just short of the arrow. It sits above the gesture bar, or
 * on top of the keyboard while you type.
 */
@Composable
private fun BottomStripSlot(hand: Hand, content: @Composable () -> Unit) {
    val besideArrow = DueNorthLayout.ArrowEnd - tapSlack() + DueNorthLayout.TapTarget + DueNorthLayout.IconGap
    val edge = DueNorthLayout.ContentPadding
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.ime)
                    .add(WindowInsets(bottom = DueNorthLayout.ArrowBottom - tapSlack())),
            ),
        contentAlignment = Alignment.BottomStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(DueNorthLayout.TapTarget)
                // Absolute: the arrow's side is the screen's right (right hand) or left (left hand).
                .absolutePadding(
                    left = if (hand == Hand.Left) besideArrow else edge,
                    right = if (hand == Hand.Left) edge else besideArrow,
                ),
            contentAlignment = Alignment.CenterStart,
        ) { content() }
    }
}

/** Half the difference between the tap target and the visible circle. */
private fun tapSlack(): Dp = (DueNorthLayout.TapTarget - DueNorthLayout.ArrowCircle) / 2

/**
 * The big lowercase title. Slides left 60dp per section (panorama parallax,
 * 550 ms) and cross-fades when its text changes ("apps" ↔ "settings").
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
        if (title == null) return@AnimatedContent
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

/** The 30sp secondary word under the title. Rises in and sinks away as it changes. */
@Composable
private fun SectionWord(section: String?) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    AnimatedContent(
        targetState = section,
        transitionSpec = {
            if (fullMotion) {
                (fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) + slideInVertically(tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo)) { it / 2 }) togetherWith
                    (fadeOut(tween(DueNorthMotion.FADE_OUT_MS)) + slideOutVertically(tween(DueNorthMotion.FADE_OUT_MS)) { it / 3 })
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
private fun GhostWord(word: String, parallax: Int, drift: Boolean) {
    val fullMotion = DueNorthTheme.motion.fullMotion
    // Now playing: the word glides left and back over ~40 s, like a slow
    // camera pan. Off with reduce motion or battery saver (ambient motion).
    val drifting = drift && DueNorthTheme.motion.ambientMotion
    val driftProgress = if (drifting) {
        rememberInfiniteTransition(label = "ghostDrift").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(MusicMotion.GHOST_DRIFT_MS, easing = LinearEasing), RepeatMode.Reverse),
            label = "ghostDriftProgress",
        )
    } else {
        null
    }
    // Moves at half the title's speed: the difference reads as depth.
    val offsetX by animateDpAsState(
        targetValue = -(DueNorthMotion.ParallaxStep / 2) * parallax,
        animationSpec = if (fullMotion) tween(DueNorthMotion.PARALLAX_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "ghostParallax",
    )
    // The word hangs off the "start" edge: left, or right when mirrored for the right hand.
    // It slides in from that edge (negative x is left), so it arrives from the side it's nearest.
    val fromStart = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -1 else 1
    val slidePx = with(LocalDensity.current) { DueNorthMotion.GhostSlide.roundToPx() } * fromStart
    AnimatedContent(
        targetState = word,
        transitionSpec = {
            if (fullMotion) {
                (fadeIn(tween(DueNorthMotion.GHOST_ENTER_MS)) +
                    slideInHorizontally(tween(DueNorthMotion.GHOST_ENTER_MS, easing = DueNorthMotion.EaseOutExpo)) { slidePx }) togetherWith
                    (fadeOut(tween(DueNorthMotion.GHOST_EXIT_MS)) +
                        slideOutHorizontally(tween(DueNorthMotion.GHOST_EXIT_MS)) { slidePx })
            } else {
                fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
            }
        },
        label = "ghostWord",
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = DueNorthLayout.GhostStart, top = DueNorthLayout.GhostTop)
            .graphicsLayer {
                translationX = offsetX.toPx() - (driftProgress?.value ?: 0f) * MusicMotion.GhostDriftDistance.toPx()
            },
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
 * Your scrolling text (settings › look › scrolling text), in the ghost word's
 * face, a little more opaque, on the line just above it:
 *
 *   ┌──────────────────────────────┐
 *   │   good morn‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹│ ← glides left at a steady, slow speed
 *   │ saturday                     │ ← ghost word, slightly overlapped
 *
 * The first pass starts where the text would rest (so it's readable the
 * moment home appears); after that it enters from the right edge and leaves
 * by the left, again and again. With reduce motion it simply rests there.
 *
 * It fades in and out when it appears, changes, or you leave home.
 */
@Composable
private fun Marquee(text: String?) {
    AnimatedContent(
        targetState = text,
        transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
        label = "marquee",
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = DueNorthLayout.MarqueeTop),
    ) { words ->
        if (words != null) MarqueeLine(words)
    }
}

@Composable
private fun MarqueeLine(text: String) {
    val scrolling = DueNorthTheme.motion.fullMotion
    val density = LocalDensity.current
    val restPx = with(density) { DueNorthLayout.GhostStart.roundToPx() }

    // Widths in pixels, learned once things are measured. (0 = not yet.)
    var lanePx by remember { mutableIntStateOf(0) }
    var textPx by remember { mutableIntStateOf(0) }

    // The text's x position, in pixels from the screen's left edge.
    // Animatable is a value you can animate from a coroutine, step by step.
    val x = remember { Animatable(restPx.toFloat()) }
    LaunchedEffect(scrolling, lanePx, textPx) {
        if (!scrolling || lanePx == 0 || textPx == 0) {
            x.snapTo(restPx.toFloat())
            return@LaunchedEffect
        }
        val pxPerSecond = DueNorthMotion.MARQUEE_DP_PER_SECOND * density.density
        // Glide from wherever it is now until it has left by the left edge, then
        // jump to just past the right edge and go round again. Constant speed,
        // so the time each pass takes depends on how far it has to travel.
        while (true) {
            val end = -textPx.toFloat()
            val millis = ((x.value - end) / pxPerSecond * 1_000).toInt().coerceAtLeast(0)
            x.animateTo(end, tween(millis, easing = LinearEasing))
            x.snapTo(lanePx.toFloat())
        }
    }

    // A tiny custom layout: the lane is the full screen width, and the text
    // inside is measured as wide as it likes (one long line, never wrapped).
    Layout(
        content = {
            Text(
                text = text,
                style = DueNorthTheme.type.marquee,
                color = DueNorthTheme.colors.marquee,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.onSizeChanged { textPx = it.width },
            )
        },
        modifier = Modifier.fillMaxWidth().onSizeChanged { lanePx = it.width },
    ) { measurables, constraints ->
        val line = measurables.single().measure(Constraints(maxHeight = constraints.maxHeight))
        layout(constraints.maxWidth, line.height) {
            if (scrolling) {
                // place() ignores the mirrored right-hand layout: English always scrolls right to left.
                // The x value is read inside the layer block, so each frame only moves pixels:
                // no recomposition, no re-measuring.
                line.placeWithLayer(0, 0) { translationX = x.value }
            } else {
                // At rest it hangs off the same edge as the ghost word (the right, in right-handed mode).
                line.placeRelative(restPx, 0)
            }
        }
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
