package app.duenorth.launcher.core.designsystem.components

import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import app.duenorth.launcher.core.designsystem.ArcSide
import app.duenorth.launcher.core.designsystem.ArrowMenuGeometry
import app.duenorth.launcher.core.designsystem.ArrowMenuTokens
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.luminosityMatrix
import app.duenorth.launcher.core.designsystem.then
import app.duenorth.launcher.data.settings.Hand
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The arrow shortcuts: press and hold the arrow on home, slide onto a
 * shortcut, let go to open it ("bloom on acrylic", mockup D).
 *
 *   phase      what you see                                   how long
 *   ────────   ─────────────────────────────────────────────  ───────────────
 *   Closed     just home
 *   Holding    a ring draws round the arrow; it sinks a bit   long-press time
 *              (lift now = a normal tap: all apps)            (≈400 ms)
 *   Open       home slides behind frosted acrylic; bubbles     280 ms frost,
 *              spring out of the arrow, 22 ms apart            springy bubbles
 *              row by row, like a honeycomb round the arrow
 *              slide: the bubble under your thumb lifts,
 *              lights its edge, and its name appears
 *   Resting    let go anywhere else: it stays up. tap a bubble
 *              to open it, hold one for its options, tap
 *              anywhere else (or the arrow, or back) to close
 *   Context    a bubble's options (rest on it while sliding,
 *              or hold it while resting)
 *   Leaving    a bubble swells into its app                    300 ms
 *              or everything shrinks back into the arrow       200 ms
 *
 * Who does what:
 *
 *   CircledArrowButton ──(press / hold / slide / let go)──▶ ArrowMenuState
 *                                                              │ animations
 *   DueNorthShell ── Modifier.arrowMenuFrost ◀── frost ────────┤ (Animatables)
 *               └── ArrowMenuOverlay        ◀── bubbles, ring ─┘
 *
 * The state only knows positions and numbers. What a shortcut *is* (an app)
 * lives in feature/home/ArrowShortcuts.kt, so this file stays reusable.
 */

/**
 * One shortcut in the arc. [icon] draws inside the bubble. [hasOptions] is
 * false for a shortcut with no options menu (like settings), so resting on it
 * does nothing special.
 */
@Immutable
data class ArrowMenuItem(
    val key: String,
    val label: String,
    val hasOptions: Boolean = true,
    /** What TalkBack calls it; null = "open <label>". Items with the same action are offered once. */
    val actionLabel: String? = null,
    val icon: @Composable () -> Unit,
)

/**
 * The shortcuts and what opening one does. [onOpen] gets the shortcut's
 * index and its bubble's rectangle on screen (window pixels), so the app can
 * grow out of it; the rectangle is null when TalkBack opened it.
 */
@Immutable
data class ArrowMenu(
    val items: List<ArrowMenuItem>,
    val onOpen: (index: Int, bounds: Rect?) -> Unit,
    /**
     * The options for shortcut [index] (a ContextMenu), shown when you rest
     * your thumb on its bubble. Call onDismiss when it closes. null = no options.
     */
    val options: (@Composable (index: Int, onDismiss: () -> Unit) -> Unit)? = null,
)

/** Everything the menu animates. One per shell; see [rememberArrowMenuState]. */
@Stable
class ArrowMenuState internal constructor(private val scope: CoroutineScope) {

    /**
     * Resting: you let go without picking, so the bubbles stay up: tap one to
     * open it, press and hold one for its options, tap anywhere else to close.
     * Context: a bubble's options are showing.
     */
    enum class Phase { Closed, Holding, Open, Resting, Context, Leaving }

    /** The menu is up and waiting for taps (the finger has lifted). */
    val isResting: Boolean get() = phase == Phase.Resting || phase == Phase.Context

    var phase by mutableStateOf(Phase.Closed)
        private set

    /** The bubble under your thumb, or null. */
    var picked by mutableStateOf<Int?>(null)
        private set

    /** The bubble swelling into its app while you let go, or null. */
    var launching by mutableStateOf<Int?>(null)
        private set

    /** The hold ring: 0 → 1 over the long-press time. */
    val ring = Animatable(0f)

    /** 0 = home clear, 1 = home fully behind the acrylic. */
    val frost = Animatable(0f)

    /** 0 → 1 while the picked bubble swells away into its app. */
    val swell = Animatable(0f)

    /**
     * One grow value per bubble: 0 = tucked inside the arrow, 1 = in its place.
     * A list of Animatables so each one can spring on its own, a little after
     * the one before (the stagger).
     */
    private val bubbles = mutableStateListOf<Animatable<Float, AnimationVector1D>>()

    /** How far bubble [index] has grown. Read it in draw/layer blocks so frames don't recompose. */
    fun grow(index: Int): Float = bubbles.getOrNull(index)?.value ?: 0f

    // ----- geometry, in window pixels; filled in by the arrow and the overlay -----

    /** The arrow's centre. */
    var arrowCenter by mutableStateOf(Offset.Unspecified)
        internal set

    /** The arrow's top-left: your finger arrives relative to it. */
    internal var arrowOrigin = Offset.Zero
    internal var centers: List<Offset> = emptyList()
    internal var bubblePx = 0f
    internal var reachPx = 0f
    internal var cancelPx = 0f
    internal var stickPx = 0f

    /** Which way the bubbles fan out (set by the overlay from the hand setting). */
    internal var side = ArcSide.TopRight

    /** The animation currently running. A new step cancels it and takes over from wherever things are. */
    private var job: Job? = null

    /** Counts down while your thumb rests on one bubble; see [ArrowMenuTokens.DWELL_MS]. */
    private var dwell: Job? = null
    private var dwellEnabled: List<Boolean> = emptyList()
    private var haptics: HapticFeedback? = null

    /** The options showing were opened from [Phase.Resting], so closing them goes back there. */
    private var optionsFromResting = false

    /** Finger down on the arrow: start drawing the hold ring. */
    internal fun press(ringMillis: Long) {
        phase = Phase.Holding
        picked = null
        animate {
            ring.snapTo(0f)
            ring.animateTo(1f, tween(ringMillis.toInt(), easing = LinearEasing))
        }
    }

    /** It was a tap (or the finger wandered off): put the ring away. */
    internal fun cancelPress() {
        if (phase != Phase.Holding) return
        phase = Phase.Closed
        animate { ring.animateTo(0f, tween(ArrowMenuTokens.CLOSE_MS)) }
    }

    /** Held long enough: frost home and let the bubbles out. */
    internal fun open(count: Int, fullMotion: Boolean, haptics: HapticFeedback, hasOptions: List<Boolean>) {
        phase = Phase.Open
        picked = null
        launching = null
        this.haptics = haptics
        dwellEnabled = hasOptions
        optionsFromResting = false
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        while (bubbles.size < count) bubbles += Animatable(0f)
        while (bubbles.size > count) bubbles.removeAt(bubbles.lastIndex)
        // The bloom order only depends on the layout's shape, so work it out in dp (no screen needed).
        val order = ArrowMenuGeometry.bloomOrder(
            ArrowMenuGeometry.spots(
                count, side,
                bubble = ArrowMenuTokens.Bubble.value,
                gap = ArrowMenuTokens.Gap.value,
                minRadius = side.firstRowRadius().value,
                maxRise = ArrowMenuTokens.TopReach.value,
            ),
        )
        animate {
            ring.snapTo(0f) // the bubbles take over from the ring
            swell.snapTo(0f)
            launch { frost.animateTo(1f, tween(ArrowMenuTokens.FROST_IN_MS, easing = DueNorthMotion.EaseOutExpo)) }
            bubbles.forEachIndexed { i, bubble ->
                launch {
                    if (fullMotion) {
                        // One stagger through the honeycomb: row by row out from the arrow.
                        delay(order.getOrElse(i) { i } * ArrowMenuTokens.STAGGER_MS)
                        bubble.animateTo(1f, spring(ArrowMenuTokens.BLOOM_DAMPING, ArrowMenuTokens.BLOOM_STIFFNESS))
                    } else {
                        // Reduce motion: they fade in where they are, all together.
                        bubble.animateTo(1f, tween(DueNorthMotion.CROSSFADE_MS))
                    }
                }
            }
        }
    }

    /** Your finger moved, [fingerInArrow] relative to the arrow's top-left. */
    internal fun slide(fingerInArrow: Offset, haptics: HapticFeedback) {
        if (phase != Phase.Open) return
        val finger = arrowOrigin + fingerInArrow
        // current + stick: the picked bubble holds on, so a thumb between two doesn't flicker.
        val now = ArrowMenuGeometry.pick(finger, arrowCenter, centers, reachPx, cancelPx, current = picked, stick = stickPx)
        if (now != picked) {
            picked = now
            // A light tick each time the pick changes, like moving between choices in settings.
            if (now != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            // Start counting again: resting here long enough shows this bubble's options.
            dwell?.cancel()
            if (now != null && dwellEnabled.getOrElse(now) { false }) {
                dwell = scope.launch {
                    delay(ArrowMenuTokens.DWELL_MS)
                    if (phase == Phase.Open && picked == now) showOptions()
                }
            }
        }
    }

    /** Your thumb rested on the picked bubble: show its options. Letting go now opens nothing. */
    private fun showOptions() {
        optionsFromResting = false
        phase = Phase.Context
        haptics?.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** Finger up. On a bubble: open it. Anywhere else: put everything away. */
    internal fun release(menu: ArrowMenu, haptics: HapticFeedback) {
        dwell?.cancel()
        when (phase) {
            Phase.Holding -> cancelPress()
            // Let go on a bubble: open it. Anywhere else: the menu stays up for taps.
            Phase.Open -> picked?.let { openItem(it, menu, haptics) } ?: rest()
            // Options are showing: they stay up until you pick one or tap away.
            else -> Unit
        }
    }

    /** The finger lifted without picking: keep everything up, waiting for a tap. */
    private fun rest() {
        picked = null
        phase = Phase.Resting
    }

    /** A tap while resting ([window] in window pixels): on a bubble opens it, anywhere else closes. */
    internal fun tapAt(window: Offset, menu: ArrowMenu) {
        if (phase != Phase.Resting) return
        val index = bubbleAt(window)
        val feedback = haptics
        if (index != null && feedback != null) openItem(index, menu, feedback) else dismiss()
    }

    /** Press and hold while resting: on a bubble, show its options. */
    internal fun holdAt(window: Offset) {
        if (phase != Phase.Resting) return
        val index = bubbleAt(window) ?: return
        if (!dwellEnabled.getOrElse(index) { false }) return
        picked = index
        optionsFromResting = true
        phase = Phase.Context
        haptics?.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** The options closed. If they came from resting, go back to resting; otherwise close it all. */
    internal fun closeOptions() {
        if (phase != Phase.Context) return
        if (optionsFromResting) {
            optionsFromResting = false
            picked = null
            phase = Phase.Resting
        } else {
            dismiss()
        }
    }

    private fun bubbleAt(window: Offset): Int? =
        ArrowMenuGeometry.pick(window, arrowCenter, centers, reachPx, cancelZone = 0f)

    /** Close without opening anything (finger lifted elsewhere, or the system took the touch). */
    internal fun dismiss() {
        dwell?.cancel()
        if (phase == Phase.Closed) return
        phase = Phase.Leaving
        picked = null
        animate(onDone = ::finish) {
            launch { ring.animateTo(0f, tween(ArrowMenuTokens.CLOSE_MS)) }
            launch { frost.animateTo(0f, tween(ArrowMenuTokens.CLOSE_MS)) }
            bubbles.forEach { launch { it.animateTo(0f, tween(ArrowMenuTokens.CLOSE_MS)) } }
        }
    }

    private fun openItem(index: Int, menu: ArrowMenu, haptics: HapticFeedback) {
        phase = Phase.Leaving
        launching = index
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        // Optimistic: ask Android to open the app right now, and let the
        // swell play while its window grows out of the bubble.
        menu.onOpen(index, bubbleBounds(index))
        animate(onDone = ::finish) {
            launch { swell.animateTo(1f, tween(ArrowMenuTokens.LAUNCH_MS, easing = DueNorthMotion.EaseOutExpo)) }
            launch { frost.animateTo(0f, tween(ArrowMenuTokens.LAUNCH_MS)) }
            bubbles.forEachIndexed { i, bubble ->
                if (i != index) launch { bubble.animateTo(0f, tween(ArrowMenuTokens.CLOSE_MS)) }
            }
        }
    }

    /** Back to closed, everything at rest. Also used if home goes away mid-gesture. */
    internal fun reset() {
        job?.cancel()
        dwell?.cancel()
        phase = Phase.Closed
        picked = null
        launching = null
        scope.launch {
            ring.snapTo(0f)
            frost.snapTo(0f)
            swell.snapTo(0f)
            bubbles.forEach { it.snapTo(0f) }
        }
    }

    private fun finish() {
        if (phase == Phase.Closed || phase == Phase.Holding) return
        phase = Phase.Closed
        picked = null
        launching = null
    }

    private fun bubbleBounds(index: Int): Rect? {
        val c = centers.getOrNull(index) ?: return null
        return Rect(c, bubblePx / 2)
    }

    /**
     * Cancels whatever was animating and starts [block]. [onDone] runs only
     * if [block] finished on its own (not when a newer step took over).
     */
    private fun animate(onDone: (() -> Unit)? = null, block: suspend CoroutineScope.() -> Unit) {
        job?.cancel()
        job = scope.launch {
            coroutineScope { block() }
            onDone?.invoke()
        }
    }
}

@Composable
fun rememberArrowMenuState(): ArrowMenuState {
    val scope = rememberCoroutineScope()
    return remember(scope) { ArrowMenuState(scope) }
}

/** How far out the honeycomb's first row sits: further in a corner, to clear your thumb. */
internal fun ArcSide.firstRowRadius() = if (this == ArcSide.TopRight) ArrowMenuTokens.Radius else ArrowMenuTokens.CornerRadius

/** Which arc fits where the arrow is. */
internal fun Hand.arcSide(): ArcSide = when (this) {
    Hand.Both -> ArcSide.TopRight
    Hand.Right -> ArcSide.BottomRight
    Hand.Left -> ArcSide.BottomLeft
}

/*
 * Home behind acrylic. While the menu is open, everything on home (title,
 * rows, ghost word) is drawn through the same recipe as the glass well:
 *
 *   home ──▶ blur (up to 26dp) ──▶ saturate 140% + luminosity ──▶ screen
 *
 * then ArrowMenuOverlay lays the tint, grain and light pool on top. It's a
 * RenderEffect on the layer, so it runs on the GPU, and when the menu is
 * closed the effect is removed entirely (no cost while you're not using it).
 * High contrast skips the blur: the overlay draws a solid sheet instead.
 */
@Composable
internal fun Modifier.arrowMenuFrost(state: ArrowMenuState): Modifier = acrylicFrost { state.frost.value }

/**
 * Home behind acrylic, as far as [progress] says (0 = clear, 1 = fully frosted).
 * Shared by quick access and the mode picker, so both look the same.
 */
@Composable
internal fun Modifier.acrylicFrost(progress: () -> Float): Modifier {
    val colors = DueNorthTheme.colors
    val blurPx = with(LocalDensity.current) { ArrowMenuTokens.FrostBlur.toPx() }
    val solid = colors.solidSurfaces
    // The colour half of the recipe never changes while the menu is open, so build it once per theme.
    val colourFilter = remember(colors.glassLuminance) {
        val saturate = ColorMatrix().apply { setToSaturation(1.4f) }
        ColorMatrixColorFilter(saturate.then(luminosityMatrix(DueNorthLayout.GlassLuminosity, colors.glassLuminance)).values)
    }
    return graphicsLayer {
        val f = progress()
        renderEffect = if (solid || f < 0.01f) {
            null
        } else {
            val radius = blurPx * f
            RenderEffect.createChainEffect(
                RenderEffect.createColorFilterEffect(colourFilter), // outer: applied second
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP), // inner: applied first
            ).asComposeRenderEffect()
        }
    }
}

/**
 * The acrylic sheet itself: a glass tint and a little grain over the blurred home,
 * as far as [progress] says. Shared by quick access and the mode picker, so both
 * frost the same. High contrast swaps it for a near-solid background.
 */
@Composable
internal fun Modifier.acrylicSheet(progress: () -> Float): Modifier {
    val colors = DueNorthTheme.colors
    val grain = rememberGrainBrush()
    val tint = colors.glassTint.compositeOver(colors.wellFill)
    return drawBehind {
        val f = progress()
        if (f <= 0f) return@drawBehind
        if (colors.solidSurfaces) {
            drawRect(colors.background, alpha = ArrowMenuTokens.SOLID_SHEET_ALPHA * f)
        } else {
            drawRect(tint, alpha = f)
            drawRect(grain, alpha = ArrowMenuTokens.GRAIN_ALPHA * f)
        }
    }
}

/**
 * The acrylic sheet, the hold ring, the bubbles and the picked name.
 * Draws over the whole screen (status bar included) but never takes touches:
 * your finger stays with the arrow from press to release.
 */
@Composable
internal fun ArrowMenuOverlay(state: ArrowMenuState, menu: ArrowMenu?, hand: Hand) {
    // Before anything else (even while closed), so the state knows the shape when the menu opens.
    val arcSide = hand.arcSide()
    SideEffect { state.side = arcSide }
    if (menu == null || menu.items.isEmpty() || state.phase == ArrowMenuState.Phase.Closed) return
    val center = state.arrowCenter
    if (!center.isSpecified) return

    val density = LocalDensity.current
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    val side = hand.arcSide()
    val count = menu.items.size

    val bubblePx: Float
    val centers: List<Offset>
    with(density) {
        bubblePx = ArrowMenuTokens.Bubble.toPx()
        centers = remember(center, count, side, density) {
            ArrowMenuGeometry.centers(
                count, center, side,
                bubble = bubblePx,
                gap = ArrowMenuTokens.Gap.toPx(),
                minRadius = side.firstRowRadius().toPx(),
                maxRise = ArrowMenuTokens.TopReach.toPx(),
            )
        }
        // Hand the geometry to the state, so picking matches exactly what's drawn.
        val reach = bubblePx / 2 + ArrowMenuTokens.Reach.toPx()
        val cancel = ArrowMenuTokens.CancelZone.toPx()
        val stick = ArrowMenuTokens.PickStick.toPx()
        SideEffect {
            state.centers = centers
            state.bubblePx = bubblePx
            state.reachPx = reach
            state.cancelPx = cancel
            state.stickPx = stick
        }
    }

    // Where this overlay starts on screen, so window positions can be turned into ours.
    var origin by remember { mutableStateOf(Offset.Zero) }
    val ringColor = colors.text.copy(alpha = ArrowMenuTokens.RING_ALPHA)
    val poolColor = colors.text.copy(alpha = ArrowMenuTokens.LIGHT_POOL_ALPHA)
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    val resting = state.phase == ArrowMenuState.Phase.Resting
    val latestMenu by rememberUpdatedState(menu)
    // Back closes the menu while it's waiting for taps (the options popup handles its own back).
    BackHandler(enabled = resting) { state.dismiss() }

    Box(
        contentAlignment = AbsoluteAlignment.TopLeft, // screen-left even in the mirrored right-hand layout
        modifier = Modifier
            .fillMaxSize()
            // Reach up under the status bar too, so the frost covers the whole screen.
            .layout { measurable, constraints ->
                val tall = constraints.copy(minHeight = constraints.maxHeight + statusBarPx, maxHeight = constraints.maxHeight + statusBarPx)
                val placeable = measurable.measure(tall)
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -statusBarPx) }
            }
            .onGloballyPositioned { origin = it.positionInWindow() }
            // Only while resting does the overlay take touches: tap a bubble to open it,
            // hold one for its options, tap anywhere else to close. (While your finger is
            // still down from the arrow, it belongs to the arrow, so nothing is attached here.)
            .then(
                if (resting) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { state.tapAt(it + origin, latestMenu) },
                            onLongPress = { state.holdAt(it + origin) },
                        )
                    }
                } else {
                    Modifier
                },
            )
            .acrylicSheet { state.frost.value }
            .drawBehind {
                val f = state.frost.value
                val local = center - origin
                // (The tint and grain come from acrylicSheet, just before this.)
                if (f > 0f && !colors.solidSurfaces) {
                    val pool = ArrowMenuTokens.LightPool.toPx()
                    drawCircle(
                        Brush.radialGradient(listOf(poolColor, Color.Transparent), center = local, radius = pool),
                        radius = pool, center = local, alpha = f,
                    )
                }
                val r = state.ring.value
                if (r > 0f) {
                    val ringRadius = ArrowMenuTokens.RingDiameter.toPx() / 2
                    drawArc(
                        color = ringColor,
                        startAngle = -90f, // from the top, clockwise
                        sweepAngle = 360f * r,
                        useCenter = false,
                        topLeft = local - Offset(ringRadius, ringRadius),
                        size = Size(ringRadius * 2, ringRadius * 2),
                        style = Stroke(ArrowMenuTokens.RingStroke.toPx(), cap = StrokeCap.Round),
                    )
                }
            },
    ) {
        val picked = state.picked
        val neighbourPx = with(density) { ArrowMenuTokens.NeighbourDistance.toPx() }
        centers.forEachIndexed { i, c ->
            val isNeighbour = picked != null && i != picked &&
                ArrowMenuGeometry.distance(c, centers[picked]) < neighbourPx
            val item = menu.items[i]
            // key(): each bubble's state (its icon) follows its shortcut, not its
            // slot, so removing one doesn't leave its picture behind in the next.
            key(item.key) {
                Bubble(
                    item = item,
                    index = i,
                    state = state,
                    at = c - origin,
                    from = center - origin,
                    picked = i == picked,
                    neighbour = isNeighbour,
                    fullMotion = fullMotion,
                )
            }
        }
        // Resting on a bubble: its options pop up beside it (anchored to an invisible box over the bubble).
        val options = menu.options
        if (state.phase == ArrowMenuState.Phase.Context && picked != null && options != null) {
            val at = centers.getOrNull(picked)?.minus(origin)
            if (at != null) {
                val half = bubblePx / 2
                Box(
                    Modifier
                        .absoluteOffset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) }
                        .size(ArrowMenuTokens.Bubble),
                ) { options(picked) { state.closeOptions() } }
            }
        }
        val pickedName = picked?.let { menu.items.getOrNull(it)?.label }
        PickedLabel(
            label = when (state.phase) {
                // While the options show, they name the app, so the label steps aside.
                ArrowMenuState.Phase.Context -> null
                ArrowMenuState.Phase.Resting -> "quick access" to "tap to open · hold for options"
                else -> pickedName?.let { it to "release to open" }
            },
            centers = centers.map { it - origin },
            bubblePx = bubblePx,
            side = side,
        )
    }
}

/** One glass bubble. It grows out of the arrow ([from]) to its place ([at]). */
@Composable
private fun Bubble(
    item: ArrowMenuItem,
    index: Int,
    state: ArrowMenuState,
    at: Offset,
    from: Offset,
    picked: Boolean,
    neighbour: Boolean,
    fullMotion: Boolean,
) {
    val colors = DueNorthTheme.colors
    val lift by animateFloatAsState(
        targetValue = if (picked && fullMotion) ArrowMenuTokens.PICK_SCALE else 1f,
        // A firmer spring than the bloom: lifting shouldn't wobble as your thumb moves along.
        animationSpec = spring(ArrowMenuTokens.LIFT_DAMPING, ArrowMenuTokens.LIFT_STIFFNESS),
        label = "bubbleLift",
    )
    // The reveal light, quick in and slow out (like rows on home).
    val litMs = if (picked || neighbour) DueNorthMotion.REVEAL_IN_MS else DueNorthMotion.REVEAL_OUT_MS / 3
    val solid = colors.solidSurfaces
    val fill by animateColorAsState(
        targetValue = when {
            picked -> colors.text.copy(alpha = ArrowMenuTokens.PICKED_FILL_ALPHA).compositeOver(if (solid) colors.background else Color.Transparent)
            solid -> colors.background
            else -> colors.background.copy(alpha = ArrowMenuTokens.BUBBLE_FILL_ALPHA)
        },
        animationSpec = tween(litMs),
        label = "bubbleFill",
    )
    val edge by animateColorAsState(
        targetValue = colors.text.copy(
            alpha = when {
                picked -> ArrowMenuTokens.PICKED_EDGE_ALPHA
                neighbour -> ArrowMenuTokens.NEIGHBOUR_EDGE_ALPHA
                solid -> ArrowMenuTokens.PICKED_EDGE_ALPHA
                else -> ArrowMenuTokens.BUBBLE_EDGE_ALPHA
            },
        ),
        animationSpec = tween(litMs),
        label = "bubbleEdge",
    )
    val half = with(LocalDensity.current) { ArrowMenuTokens.Bubble.toPx() / 2 }
    Box(
        Modifier
            // absoluteOffset: screen pixels, unaffected by the mirrored right-hand layout.
            .absoluteOffset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) }
            .size(ArrowMenuTokens.Bubble)
            .graphicsLayer {
                // All of this is read while drawing, so every animation frame
                // just moves pixels: nothing recomposes.
                val grow = state.grow(index)
                val swell = if (state.launching == index) 1f + (ArrowMenuTokens.LAUNCH_SCALE - 1f) * state.swell.value else 1f
                val scale = (if (fullMotion) grow else 1f) * lift * swell
                scaleX = scale
                scaleY = scale
                if (fullMotion) {
                    // Travel out from the arrow as it grows (and a touch past, with the spring's overshoot).
                    translationX = (from.x - at.x) * (1f - grow)
                    translationY = (from.y - at.y) * (1f - grow)
                }
                alpha = if (state.launching == index) 1f - state.swell.value else grow.coerceIn(0f, 1f)
            }
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, edge, CircleShape),
        contentAlignment = Alignment.Center,
    ) { item.icon() }
}

/**
 * The picked shortcut's name. Two-handed it sits under the arc, lined up
 * with the screen's right edge; one-handed it sits above the quarter circle,
 * on your thumb's side.
 */
@Composable
private fun PickedLabel(label: Pair<String, String>?, centers: List<Offset>, bubblePx: Float, side: ArcSide) {
    val type = DueNorthTheme.type
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    val density = LocalDensity.current
    val alignRight = side != ArcSide.BottomLeft
    val below = side == ArcSide.TopRight
    val risePx = with(density) { ArrowMenuTokens.LabelRise.roundToPx() }
    AnimatedContent(
        targetState = label,
        transitionSpec = {
            val appearing = initialState == null
            val swap = when {
                // First name: it rises into place.
                fullMotion && appearing ->
                    (fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) + slideInVertically(tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo)) { risePx }) togetherWith
                        fadeOut(tween(DueNorthMotion.FADE_OUT_MS))
                // Sliding from one bubble to the next: a quick swap in place. Rising
                // again every time made the label bob up and down as you moved.
                else -> fadeIn(tween(ArrowMenuTokens.LABEL_SWAP_MS)) togetherWith fadeOut(tween(ArrowMenuTokens.LABEL_SWAP_MS))
            }
            // using(null): no size animation. The label is lined up by its width,
            // so a growing/shrinking box would slide it sideways while it swaps.
            swap.using(null)
        },
        label = "arrowMenuLabel",
        // Old and new names share an edge while they swap, so neither jumps.
        contentAlignment = if (alignRight) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft,
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                if (centers.isNotEmpty()) {
                val edge = ArrowMenuTokens.LabelEdge.roundToPx()
                val gap = ArrowMenuTokens.LabelGap.roundToPx()
                val x = if (alignRight) constraints.maxWidth - edge - placeable.width else edge
                val y = if (below) {
                    (centers.maxOf { it.y } + bubblePx / 2).roundToInt() + gap
                } else {
                    (centers.minOf { it.y } - bubblePx / 2).roundToInt() - gap - placeable.height
                }
                placeable.place(x, y) // place(), not placeRelative(): ignores the mirrored layout
                }
            }
        },
    ) { text ->
        if (text == null) return@AnimatedContent
        val (name, caption) = text
        Column(horizontalAlignment = if (alignRight) AbsoluteAlignment.Right else AbsoluteAlignment.Left) {
            Text(name, style = type.itemName, color = colors.text, textAlign = if (alignRight) TextAlign.Right else TextAlign.Left)
            Text(caption.uppercase(), style = type.label, color = colors.textSecondary)
        }
    }
}

/**
 * Acrylic's grain: a small tile of random grey pixels, repeated across the
 * screen. Made once; drawing it is a single textured rectangle.
 */
@Composable
private fun rememberGrainBrush(): Brush = remember {
    ShaderBrush(ImageShader(grainTile(), TileMode.Repeated, TileMode.Repeated))
}

private fun grainTile(size: Int = 128): ImageBitmap {
    val random = Random(7) // fixed seed: the same grain every time, no shimmer between openings
    val pixels = IntArray(size * size) {
        val v = random.nextInt(256)
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return createBitmap(size, size).apply { setPixels(pixels, 0, size, 0, 0, size, size) }.asImageBitmap()
}
