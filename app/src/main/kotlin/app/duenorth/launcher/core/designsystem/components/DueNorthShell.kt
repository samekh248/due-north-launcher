package app.duenorth.launcher.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import app.duenorth.launcher.core.designsystem.DueNorthColors
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.LocalReveal
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.core.designsystem.RevealState
import app.duenorth.launcher.core.designsystem.SportyType
import app.duenorth.launcher.core.designsystem.SportyWords
import app.duenorth.launcher.core.designsystem.ambientFrameRate
import app.duenorth.launcher.core.designsystem.coverSide
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.rememberAmbientDrift
import app.duenorth.launcher.core.designsystem.revealSource
import app.duenorth.launcher.data.settings.Hand
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.ceil
import kotlin.math.roundToInt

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
    /**
     * Words gliding across the top, above the ghost word: your scrolling text on home,
     * or "artist · song" on the music screens while a song is loaded. null hides it.
     */
    val marquee: String? = null,
    /** The ghost word drifts slowly sideways and back (now playing). Ambient motion only. */
    val ghostDrift: Boolean = false,
    /** The 30sp secondary word under the title ("apps", "look"). null hides it. */
    val section: String? = null,
    /** How many steps the title has slid left (panorama parallax). */
    val parallax: Int = 0,
    /** How far the title and the ghost word slide per step. */
    val titleStep: Dp = DueNorthMotion.ParallaxStep,
    val ghostStep: Dp = DueNorthMotion.ParallaxStep / 2,
    /**
     * The music hub's live scroll position (2.4 = 40% of the way from albums to
     * songs). While set, the title and ghost word follow your finger instead of
     * waiting for the swipe to settle. Read only while drawing, so a swipe
     * redraws them without recomposing anything.
     */
    val liveParallax: FloatState? = null,
    /** Arrow points right (→ all apps) or left (← back). */
    val arrowPointsBack: Boolean = false,
    val arrowLabel: String,
    /** Now playing's full-width cover is up: two-handed, the arrow glides down to sit under it. */
    val arrowUnderCover: Boolean = false,
    /** A gear beside the arrow that opens settings (the music hub in a music mode, where home is hidden). */
    val settingsShortcut: Boolean = false,
    /** The mode dots at the top (home, or the music hub standing in for it). */
    val showModeDots: Boolean = false,
    /** Title, ghost word, section and scrolling text in the sporty face (workout's home). */
    val sporty: Boolean = false,
)

/*
 * The shell is every screen's frame (spec "Layers"):
 *
 *   ┌──────────────────────────────┐  ← raised screen (bevel on edges)
 *   │ ░ well: frosted, edge to edge│  ← real blur of the glows (or your photo) behind it
 *   │ ‹‹ your scrolling text ‹‹‹‹‹ │  ← home (your text) or music (artist · song)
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
    /** Home only: double-tapping beside the one-handed arrow switches thumbs. null = no lane. */
    onSwitchHand: (() -> Unit)? = null,
    /** Home only: press and hold the arrow for these shortcuts (ArrowMenu.kt). null = holding does nothing. */
    arrowMenu: ArrowMenu? = null,
    /** The gear beside the arrow, shown while [ShellChrome.settingsShortcut] is true. */
    onOpenSettings: () -> Unit = {},
    /** Your modes, for the dots and their picker (ModeSwitcher.kt). null = no dots. */
    modes: ModeSwitcher? = null,
    content: @Composable () -> Unit,
) {
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion

    // Right ↔ left switches animate (HandFlip.kt): the shell lays itself out
    // for the hand currently *shown*, which catches up with the setting.
    val targetHand = DueNorthTheme.hand
    val flip = remember { HandFlipState(targetHand) }
    val flipShiftPx = with(LocalDensity.current) { DueNorthMotion.HandFlipShift.toPx() }
    LaunchedEffect(targetHand) { flip.flipTo(targetHand, fullMotion, flipShiftPx) }
    val hand = flip.shownHand
    // Read inside graphicsLayer blocks only, so each animation frame just
    // redraws: nothing recomposes or re-measures while the rows slide.
    val flipLayer = remember(flip) {
        Modifier.graphicsLayer {
            alpha = flip.contentAlpha.value
            translationX = flip.contentShiftPx.value
        }
    }

    // Connects the glows (source) with the glass (effect) that blurs them.
    val hazeState = rememberHazeState()
    // The reveal light under your finger: neutral text colour, still with reduce motion, off in high contrast.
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

    // Two-handed, the arrow sits beside the section word; on now playing it glides down under the cover.
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val underCover = coverSide() + MusicLayout.CoverToPivots - statusBar // measured from below the status bar, like ArrowTop
    val arrowTop = animateDpAsState(
        targetValue = if (chrome.arrowUnderCover) underCover else DueNorthLayout.ArrowTop,
        animationSpec = if (fullMotion) tween(DueNorthMotion.SCREEN_ENTER_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = "arrowTop",
    )

    // The arrow shortcuts. If home goes away mid-gesture (a call comes in, say), close them.
    val menuState = rememberArrowMenuState()
    LaunchedEffect(arrowMenu == null) { if (arrowMenu == null) menuState.reset() }
    // The mode picker: the dots at the top unfold into it (ModeSwitcher.kt).
    val picker = rememberModePickerState()
    val (openPicker, closePicker) = rememberModePickerActions(picker, modes?.names?.size ?: 0)
    val dotsShown = modes != null && chrome.showModeDots
    // Leaving home (or modes going away) folds the picker away.
    LaunchedEffect(dotsShown) { if (!dotsShown && picker.open) closePicker() }

    // While quick access or the mode picker is open, home is drawn through acrylic (blurred, evened out).
    val menuFrost = Modifier.acrylicFrost { maxOf(menuState.frost.value, picker.progress.value) }

    Box(modifier.fillMaxSize().background(colors.background)) {
        GlowBackdrop(backgroundImage, Modifier.fillMaxSize().hazeSource(hazeState))

        // The frosted well covers the whole screen, edge to edge.
        GlassWell(hazeState, Modifier.matchParentSize())
        CompositionLocalProvider(LocalLayoutDirection provides direction, LocalReveal provides reveal) {
            // All of home in ONE layer, so the acrylic blurs it once. (It used to be two
            // layers, each blurred on its own: twice the GPU work every frame while open.)
            Box(Modifier.fillMaxSize().then(menuFrost)) {
                Box(Modifier.fillMaxSize().then(flipLayer)) {
                    SportyType(enabled = chrome.sporty) {
                        Marquee(chrome.marquee, sporty = chrome.sporty)
                        GhostWord(chrome.ghostWord, chrome, sporty = chrome.sporty)
                    }
                }
                // revealSource: watches touches here so rows can light up near your finger (RevealLight.kt).
                Box(Modifier.fillMaxSize().revealSource(reveal)) {
                    // Everything that mirrors fades and slides together during a hand switch.
                    Box(Modifier.fillMaxSize().then(flipLayer)) {
                        SportyType(enabled = chrome.sporty) {
                            Box(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                                ShellTitle(chrome)
                                SectionWord(chrome.section)
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                // Screens start at the very top, behind the status bar, so now playing's cover
                                // can too. All others step down to ContentTop with Modifier.belowHeader(),
                                // which also fades their edges.
                                // Bottom padding = the larger of (gesture bar + arrow strip) and
                                // (keyboard + bottom strip), so nothing ever hides behind either.
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars
                                        .add(WindowInsets(bottom = arrowZone))
                                        .union(WindowInsets.ime.add(WindowInsets(bottom = stripZone))),
                                ),
                        ) {
                            CompositionLocalProvider(LocalBottomStrip provides bottomStrip) {
                                ScaledText(content)
                            }
                        }
                        if (hand.oneHanded) {
                            bottomStrip.content?.let { stripContent ->
                                BottomStripSlot(hand, besideGear = chrome.settingsShortcut) { ScaledText(stripContent) }
                            }
                        }
                        // Inside the mirrored layer: during a hand switch it fades and slides with the rows.
                        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                            SettingsGear(visible = chrome.settingsShortcut, hand = hand, onClick = onOpenSettings)
                        }
                    }
                    // The empty space beside the arrow (only when nothing else uses the strip).
                    if (hand.oneHanded && onSwitchHand != null && bottomStrip.content == null) {
                        SwitchHandLane(hand, onSwitchHand)
                    }
                }
            }
            // The mode dots: drawn ABOVE home's layer so taps reach them. (In Compose the sibling
            // drawn last gets touches first; under home's full-screen rows they never got any.)
            // Centred, so they don't mirror or slide with a hand switch. Fade in and out with home.
            AnimatedVisibility(
                visible = dotsShown,
                enter = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)),
                exit = fadeOut(tween(DueNorthMotion.FADE_OUT_MS)),
            ) {
                // Keep the last modes while fading out (modes may already be null).
                val shown = remember { mutableStateOf(modes) }
                if (modes != null) shown.value = modes
                shown.value?.let { ModeDots(it, picker, onOpen = openPicker) }
            }
            // The mode picker: sharp, over home's acrylic. Full screen, so it lines up with the dots.
            if (modes != null) ModePickerOverlay(modes, picker, hand, onClose = closePicker)
            // The quick access menu and the arrow sit outside that layer: they stay sharp, and
            // dragging from the arrow doesn't drive the reveal light on the rows underneath
            // (which made the blurred layer redraw on every finger move).
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                // The acrylic, bubbles and name: over home, under the arrow (which stays sharp as the hub).
                ArrowMenuOverlay(menuState, arrowMenu, hand)
                CircledArrowButton(
                    pointsBack = chrome.arrowPointsBack,
                    contentDescription = chrome.arrowLabel,
                    onClick = onArrowClick,
                    menu = arrowMenu,
                    menuState = menuState,
                    modifier = Modifier
                        .arrowPosition(hand, { flip.arrowSide.value }, { arrowTop.value }, WindowInsets.navigationBars)
                        // Reduce motion: the arrow doesn't glide, it cross-fades with the rows.
                        .graphicsLayer { if (!fullMotion) alpha = flip.contentAlpha.value },
                )
            }
        }

        // The "raised screen": highlight on the top-left edges, shadow on the bottom-right.
        Box(Modifier.matchParentSize().screenBevel(colors))
    }
}

/**
 * Where the circled arrow sits. "Absolute" alignment and place() ignore the
 * mirrored layout direction, so "right" always means the screen's right.
 *
 *   off      → on the right, [top] below the status bar: beside the section word
 *              (mockup), or under now playing's cover
 *   one hand → along the bottom: [side] 0 = left corner (left thumb),
 *              1 = right corner (right thumb), in between while it glides
 */
private fun Modifier.arrowPosition(hand: Hand, side: () -> Float, top: () -> Dp, navigationBars: WindowInsets): Modifier {
    // The 60dp tap target is centred on the 50dp circle.
    val inset = DueNorthLayout.ArrowEnd - tapSlack()
    if (hand == Hand.Both) {
        return this
            .fillMaxSize()
            .wrapContentSize(AbsoluteAlignment.TopRight)
            // The lambda form reads top() while placing, so the glide recomposes nothing.
            .absoluteOffset { IntOffset(x = -inset.roundToPx(), y = (top() - tapSlack()).roundToPx()) }
    }
    // A small custom layout: measure the arrow, then place it somewhere
    // between the two corners. side() is read while *placing*, so the glide
    // only re-places the arrow each frame (no recomposition, no re-measure).
    return this
        .bottomArrowInsets(navigationBars)
        .layout { measurable, constraints ->
            val arrow = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val insetPx = inset.roundToPx()
            val leftX = insetPx
            val rightX = constraints.maxWidth - arrow.width - insetPx
            val y = constraints.maxHeight - arrow.height - (DueNorthLayout.ArrowBottom - tapSlack()).roundToPx()
            layout(constraints.maxWidth, constraints.maxHeight) {
                arrow.place(x = (leftX + (rightX - leftX) * side()).roundToInt(), y = y)
            }
        }
}

/** Fills the shell and stops above the gesture bar, so the arrow can align to its bottom. */
private fun Modifier.bottomArrowInsets(navigationBars: WindowInsets): Modifier =
    fillMaxSize().windowInsetsPadding(navigationBars)

/**
 * The one-handed bottom strip: a 60dp-tall lane level with the arrow, from the
 * screen edge to just short of the arrow (or of the gear, when it shows). It
 * sits above the gesture bar, or on top of the keyboard while you type.
 *
 *   │ strip …………………………… │ ⚙ (→) │   ← [besideGear]: stops before the gear
 */
@Composable
private fun BottomStripSlot(hand: Hand, besideGear: Boolean, content: @Composable () -> Unit) {
    val buttons = if (besideGear) 2 else 1
    val besideArrow = DueNorthLayout.ArrowEnd - tapSlack() + DueNorthLayout.TapTarget * buttons + DueNorthLayout.IconGap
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

/**
 * A music mode: home is hidden, so the music hub shows a gear right beside
 * the arrow that opens settings. Flat, no shadow, a 60dp tap target (spec
 * "Bottom buttons"), in the text colour like the arrow (icons stay neutral).
 *
 *   two-handed   music            ⚙ (→)     ← level with the arrow, top right
 *   one-handed   … mini player …
 *                            ⚙ (→)          ← level with the arrow, bottom corner
 *
 * It fades in and out (a fade is fine with reduce motion too), so going from
 * the hub into an album and back doesn't make it pop.
 */
@Composable
private fun SettingsGear(visible: Boolean, hand: Hand, onClick: () -> Unit) {
    val inset = DueNorthLayout.ArrowEnd - tapSlack()
    // Tap targets side by side: the gear's 60dp box ends where the arrow's begins.
    val besideArrow = inset + DueNorthLayout.TapTarget
    val position = when (hand) {
        Hand.Both -> Modifier
            .fillMaxSize()
            .wrapContentSize(AbsoluteAlignment.TopRight)
            .absoluteOffset(x = -besideArrow, y = DueNorthLayout.ArrowTop - tapSlack())
        else -> Modifier
            .bottomArrowInsets(WindowInsets.navigationBars)
            .wrapContentSize(if (hand == Hand.Left) AbsoluteAlignment.BottomLeft else AbsoluteAlignment.BottomRight)
            .absoluteOffset(
                x = if (hand == Hand.Left) besideArrow else -besideArrow,
                y = -(DueNorthLayout.ArrowBottom - tapSlack()),
            )
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)),
        exit = fadeOut(tween(DueNorthMotion.FADE_OUT_MS)),
        modifier = position,
    ) {
        Box(
            Modifier
                .size(DueNorthLayout.TapTarget)
                .clickable(onClickLabel = "open settings", role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(DueNorthIcons.Settings, contentDescription = "settings", size = DueNorthLayout.IconSize)
        }
    }
}

/** Half the difference between the tap target and the visible circle. */
private fun tapSlack(): Dp = (DueNorthLayout.TapTarget - DueNorthLayout.ArrowCircle) / 2

/**
 * The big lowercase title. Slides a step per section (panorama parallax,
 * 550 ms, or live under your finger in the music hub) and cross-fades when
 * its text changes ("apps" ↔ "settings").
 */
@Composable
private fun ShellTitle(chrome: ShellChrome) {
    val type = DueNorthTheme.type
    val parallaxX = rememberParallaxX(chrome.parallax, chrome.titleStep, chrome.liveParallax, "titleParallax")
    AnimatedContent(
        targetState = chrome.title to chrome.compactTitle,
        transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
        label = "title",
        modifier = Modifier
            .padding(start = DueNorthLayout.TitleStart, top = DueNorthLayout.TitleTop)
            // graphicsLayer moves it at draw time: no re-layout on every animation frame.
            .graphicsLayer { translationX = parallaxX() },
    ) { (title, compact) ->
        if (title == null) return@AnimatedContent
        val style = if (compact) type.titleSmall else type.title
        Text(
            text = title,
            style = style,
            color = DueNorthTheme.colors.text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible, // Metro-style: a long title may run off the edge
            modifier = Modifier
                .descenderRoom(style.fontSize) // keeps the tails of g, p ("settings", "apps") whole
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

/** The faint giant word (day of week, or settings section) behind the title. null: it leaves the way it came. */
@Composable
private fun GhostWord(word: String?, chrome: ShellChrome, sporty: Boolean = false) {
    val drift = chrome.ghostDrift
    // Workout home: the mode's green instead of faint white (SportyWords).
    val colors = DueNorthTheme.colors
    val color = if (sporty) SportyWords.day(colors.accent) else colors.ghost
    val fullMotion = DueNorthTheme.motion.fullMotion
    // Now playing: the word glides left and back over ~40 s, like a slow
    // camera pan. Off with reduce motion or battery saver (ambient motion).
    val drifting = drift && DueNorthTheme.motion.ambientMotion
    // Stepped a pixel at a time instead of every frame (AmbientDrift.kt).
    val driftTravelPx = with(LocalDensity.current) { MusicMotion.GhostDriftDistance.toPx() }
    val driftProgress = rememberAmbientDrift(drifting, MusicMotion.GHOST_DRIFT_MS, driftTravelPx)
    // Moves at a different speed from the title: the difference reads as depth.
    val parallaxX = rememberParallaxX(chrome.parallax, chrome.ghostStep, chrome.liveParallax, "ghostParallax")
    // The word hangs off the "start" edge: left, or right when mirrored for the right hand.
    // It slides in from that edge (negative x is left), so it arrives from the side it's nearest.
    val fromStart = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -1 else 1
    val slidePx = with(LocalDensity.current) { DueNorthMotion.GhostSlide.roundToPx() } * fromStart
    AnimatedContent(
        targetState = word,
        transitionSpec = {
            // clip = false: leaving for "no word" shrinks this to nothing, which would slice the word off.
            val change = if (fullMotion) {
                (fadeIn(tween(DueNorthMotion.GHOST_ENTER_MS)) +
                    slideInHorizontally(tween(DueNorthMotion.GHOST_ENTER_MS, easing = DueNorthMotion.EaseOutExpo)) { slidePx }) togetherWith
                    (fadeOut(tween(DueNorthMotion.GHOST_EXIT_MS)) +
                        slideOutHorizontally(tween(DueNorthMotion.GHOST_EXIT_MS)) { slidePx })
            } else {
                fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
            }
            change using SizeTransform(clip = false)
        },
        label = "ghostWord",
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = DueNorthLayout.GhostStart, top = DueNorthLayout.GhostTop)
            .ambientFrameRate(drifting) // a 38 s pan needs ~60 frames a second, not 120 (FrameRate.kt)
            .graphicsLayer {
                translationX = parallaxX() - driftProgress.value * MusicMotion.GhostDriftDistance.toPx()
            },
    ) { text ->
        if (text == null) return@AnimatedContent
        Text(
            text = text,
            style = DueNorthTheme.type.ghost,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier
                .descenderRoom(DueNorthTheme.type.ghost.fontSize) // keeps the y of "monday" whole
                .wrapContentWidth(align = Alignment.Start, unbounded = true),
        )
    }
}

/**
 * Your scrolling text (settings › look › scrolling text), in the ghost word's
 * face, a little more opaque, on the line just above it:
 *
 *   ┌──────────────────────────────┐
 *   │ning, dustin    good morning, │ ← glides left at a steady speed; the next
 *   │ saturday       └gap┘         │   pass follows close behind the end
 *                                       (ghost word below, slightly overlapped)
 *
 * The first pass starts where the text would rest (so it's readable the
 * moment home appears). It loops like a ribbon: copies of the text sit one
 * gap apart, so the start comes round again right after the end instead of
 * waiting for the screen to empty. With reduce motion it simply rests there.
 *
 * It fades in and out when it appears, changes, or you leave home.
 */
@Composable
private fun Marquee(text: String?, sporty: Boolean = false) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            // Don't clip. AnimatedContent normally cuts its content off at its own edges,
            // and those edges are the 120sp line box. Outfit's g, y, p and q hang below
            // that box (the line is as tall as the font size, the letters a bit taller),
            // so the clip was slicing their tails off. Nothing here moves or resizes,
            // so letting the letters spill past the box is safe:
            //
            //   ┌ line box ──────────────┐
            //   │ good morning, everyone │
            //   └──┬──────┬────────┬──┬──┘ ← old clip edge
            //      ╰ g    ╰ g      ╰ y╯     ← tails now drawn in full
            val crossfade = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
            crossfade using SizeTransform(clip = false)
        },
        label = "marquee",
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = DueNorthLayout.MarqueeTop),
    ) { words ->
        // Workout home: lime, the timer digits' colour, instead of faint white (SportyWords).
        val colors = DueNorthTheme.colors
        if (words != null) MarqueeLine(words, color = if (sporty) SportyWords.marquee(colors.accent) else colors.marquee)
    }
}

/**
 * One endlessly scrolling line in the marquee style, painted in [color].
 * Home's scrolling text uses it, and so does quick access for the name of
 * the app under your thumb (ArrowMenu.kt's HoverHeader).
 */
@Composable
internal fun MarqueeLine(text: String, color: Color) {
    val scrolling = DueNorthTheme.motion.fullMotion
    val density = LocalDensity.current
    val style = DueNorthTheme.type.marquee
    val restPx = with(density) { DueNorthLayout.GhostStart.roundToPx() }
    val gapPx = with(density) { DueNorthLayout.MarqueeGap.roundToPx() }

    // Lay the words out once, by hand, instead of using Text composables.
    // A TextMeasurer does what Text does internally (shape the letters, measure
    // them) and hands back a TextLayoutResult we can draw wherever we like.
    // Always left to right: in right-handed mode the screen is mirrored, but
    // English still reads (and scrolls) left to right.
    val measurer = rememberTextMeasurer()
    val line = remember(text, style, density, measurer) {
        measurer.measure(
            text = text,
            style = style,
            overflow = TextOverflow.Visible,
            softWrap = false,
            maxLines = 1,
            layoutDirection = LayoutDirection.Ltr,
            density = density,
        )
    }
    val textPx = line.size.width
    // The tails of g, y, p reach below the line box (see descenderRoom()):
    // the lane is made this much taller so they always fall inside it.
    val roomPx = (with(density) { style.fontSize.toPx() } * DueNorthLayout.DescenderRoom).roundToInt()

    // One "period" = the text plus the gap after it. Copies sit one period apart:
    //
    //   x        x + period   x + 2·period
    //   ├─ text ─┤gap├─ text ─┤gap├─ text ─┤ ...
    val periodPx = textPx + gapPx

    // The first copy's x position, in pixels from the screen's left edge.
    // Animatable is a value you can animate from a coroutine, step by step.
    val x = remember { Animatable(restPx.toFloat()) }
    LaunchedEffect(scrolling, periodPx) {
        if (!scrolling || textPx == 0) {
            x.snapTo(restPx.toFloat())
            return@LaunchedEffect
        }
        val pxPerSecond = DueNorthMotion.MARQUEE_DP_PER_SECOND * density.density
        // Glide left one period, then jump back one period. At that moment the
        // second copy is exactly where the first one was, so the jump is invisible
        // and the ribbon seems endless. Constant speed, so each glide's time
        // depends on how far it has to travel.
        while (true) {
            val end = -periodPx.toFloat()
            val millis = ((x.value - end) / pxPerSecond * 1_000).toInt().coerceAtLeast(0)
            x.animateTo(end, tween(millis, easing = LinearEasing))
            x.snapTo(0f)
        }
    }

    // One full-width lane that paints every copy itself. Why not a Text per copy,
    // each slid along on its own graphics layer? On a real Pixel those moving
    // layers cut the letters off flat just under the line, slicing the tails of
    // g and y, even with extra room around them. A plain drawing has no layer,
    // so there is no edge to cut against:
    //
    //   ┌ lane (full width, line + room) ───────────────┐
    //   │ ough faith    good morning, dustin    good mo │
    //   │    ╰g                ╰g      ╰g         ╰g    │ ← tails land inside
    //   └───────────────────────────────────────────────┘
    //
    // x is read only in the draw block, so each frame just repaints this lane:
    // no recomposition, no re-measuring.
    val laneHeight = with(density) { (line.size.height + roomPx).toDp() }
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(laneHeight)
            // TalkBack reads the words once, not each copy.
            .clearAndSetSemantics { contentDescription = text }
            .ambientFrameRate(scrolling && textPx > 0) // endless glide: ~60 frames a second (FrameRate.kt)
            .drawBehind {
                if (scrolling && textPx > 0) {
                    // Enough copies to cover the lane even when x has slid a whole
                    // period left (short text needs several; long text needs two).
                    val copies = ceil(size.width / periodPx).toInt() + 2
                    repeat(copies) { index ->
                        drawText(line, color = color, topLeft = Offset(x.value + index * periodPx, 0f))
                    }
                } else {
                    // At rest it hangs off the same edge as the ghost word (the right, in right-handed mode).
                    val restX = if (layoutDirection == LayoutDirection.Ltr) {
                        restPx.toFloat()
                    } else {
                        size.width - restPx - textPx
                    }
                    drawText(line, color = color, topLeft = Offset(restX, 0f))
                }
            },
    )
}

/**
 * Adds empty room under a big line of text so the tails of g, y, p and q stay
 * inside its box.
 *
 * Our display styles set the line height equal to the font size, but Outfit's
 * letters reach a little lower than that. Anything that clips to the box then
 * slices the tails off: AnimatedContent does by default, and any layer that
 * is fading draws into a buffer exactly the size of its box. (The scrolling
 * text draws itself instead, in a lane with the same room: see MarqueeLine.) Rather than chase each one, make the
 * box tall enough that no edge falls on a letter.
 *
 *   before                          after
 *   ┌ line box ──────┐              ┌ line box ──────┐
 *   │ monday         │              │ monday         │
 *   └──────────┬─────┘ ✂ clipped    │          ╰y    │ ← room
 *              ╰ y                  └────────────────┘
 *
 * Only the bottom grows and the text is placed at the top as before, so
 * nothing moves on screen; the box just gets taller.
 */
private fun Modifier.descenderRoom(fontSize: TextUnit): Modifier = layout { measurable, constraints ->
    val room = (fontSize.toPx() * DueNorthLayout.DescenderRoom).roundToInt()
    val line = measurable.measure(constraints.offset(vertical = -room))
    layout(line.width, line.height + room) { line.place(0, 0) }
}

/**
 * Fades content out near its top and bottom edges, so rows dissolve as they
 * scroll under the title or off the glass instead of being sliced off.
 * Draws the content into its own layer, then multiplies it by a gradient mask.
 */
fun Modifier.fadingEdges(top: Dp = DueNorthLayout.EdgeFade, bottom: Dp = DueNorthLayout.EdgeFade): Modifier =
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

/**
 * Where most screens' content goes: below the title and the arrow, dissolving
 * at its top and bottom edges. Now playing skips this while its cover is up:
 * the cover starts at the very top of the screen, behind the status bar.
 */
@Composable
fun Modifier.belowHeader(): Modifier =
    fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(top = DueNorthLayout.ContentTop)
        .fadingEdges()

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

/**
 * How far a parallax layer (title, ghost word) has slid, in px, as a function
 * to call while drawing (inside graphicsLayer), so it never recomposes:
 *
 *   live position given (music hub)  → −step × position, straight from your finger
 *   otherwise                        → −step × [steps], animated over 550 ms
 *
 * It slides toward the row's start edge: left, or right in right-handed mode
 * (where the pivot words run the other way). Reduce motion: it doesn't move.
 */
@Composable
private fun rememberParallaxX(steps: Int, step: Dp, live: FloatState?, label: String): () -> Float {
    val fullMotion = DueNorthTheme.motion.fullMotion
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    val stepPx = with(LocalDensity.current) { step.toPx() }
    // Animated in px (not steps), so leaving the hub glides from where the title is
    // even though other screens use a different step size.
    val animatedPx by animateFloatAsState(
        targetValue = if (fullMotion) steps * stepPx else 0f,
        animationSpec = if (fullMotion) tween(DueNorthMotion.PARALLAX_MS, easing = DueNorthMotion.EaseOutExpo) else snap(),
        label = label,
    )
    val liveNow by rememberUpdatedState(live?.takeIf { fullMotion })
    return { sign * (liveNow?.let { it.floatValue * stepPx } ?: animatedPx) }
}
