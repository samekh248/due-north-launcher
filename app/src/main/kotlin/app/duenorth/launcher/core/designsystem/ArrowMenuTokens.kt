package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.unit.dp

/*
 * Design tokens for quick access, the arrow shortcuts ("bloom on acrylic", mockup D).
 * Press and hold the circled arrow on home, and your shortcuts grow out of
 * it in an arc while home slides behind frosted acrylic.
 *
 *   two-handed (arrow top right)        one-handed (arrow in a corner)
 *
 *            ◯  ◯                              ◯
 *          ◯      (→)                        ◯
 *            ◯  ◯                          ◯
 *             ◯                          ◯   ◯   (→)
 *
 *   arc from straight down (slot 1)      a quarter circle from level with the
 *   round to up-left                     arrow (slot 1) up to straight above it
 *
 * The bubbles sit in two rows round the arrow (4, then 5), each spread
 * across the whole arc, so the second row falls in the first row's gaps
 * (see ArrowMenuGeometry). Settings keeps the first row's far end.
 */
object ArrowMenuTokens {
    // ----- size and layout -----

    /** Each shortcut's glass bubble. */
    val Bubble = 56.dp
    /**
     * The app's icon inside it. A themed (one-colour) glyph only fills the
     * middle two thirds of its square, so this draws it at about 22dp.
     */
    val Icon = 34.dp
    /** One of our own line icons (settings) in a bubble: the same size they are on home. */
    val LineIcon = 28.dp
    /**
     * Clear space between the two rows (rings) of bubbles: enough air that each
     * ring reads on its own, still close enough that they feel like one cluster.
     */
    val Gap = 10.dp
    /** Distance from the arrow's centre to the first row of bubbles (two-handed). */
    val Radius = 100.dp
    /** The same in a corner: a bit further out, so the first row clears your thumb. */
    val CornerRadius = 118.dp
    /**
     * Two-handed, the arrow sits near the top: no bubble's centre goes more
     * than this far above it, so the outer rows stay on screen.
     */
    val TopReach = 100.dp
    /** How far outside a bubble your thumb can be and still pick it. */
    val Reach = 20.dp
    /** Back over the arrow (within this distance of its centre) means "never mind". */
    val CancelZone = 36.dp
    /**
     * Hysteresis: the picked bubble holds on until another is this much
     * nearer, or your thumb is this far past its reach. Stops the pick
     * flickering when your thumb rests between two bubbles.
     */
    val PickStick = 14.dp
    /** The hold ring drawn around the arrow while you press. */
    val RingDiameter = 68.dp
    val RingStroke = 2.dp
    /** The picked bubble's neighbours within this distance light their edges (reveal light). */
    val NeighbourDistance = 100.dp
    /** The name under (or above) the arc. */
    val LabelGap = 20.dp
    val LabelEdge = 28.dp
    /** The faint light that pools around the arrow on the acrylic. */
    val LightPool = 260.dp
    /** Bubbles in the first row; the second row holds one more. */
    const val FIRST_ROW = 4
    /** Most shortcuts quick access holds: two rows (8 apps, then settings). */
    const val MAX_SHORTCUTS = FIRST_ROW + FIRST_ROW + 1

    // ----- the arcs, in degrees (0 = right, 90 = down, 180 = left, 270 = up) -----

    /** Two-handed: from straight down round to up-left (the arrow is near the right edge). */
    const val ARC_START = 90f
    const val ARC_END = 225f
    /** One-handed, right thumb: from level-left of the arrow up to straight above it. */
    const val CORNER_ARC_START = 180f
    const val CORNER_ARC_END = 270f

    // ----- acrylic -----

    /** How blurred home gets behind the acrylic (the well uses 26dp, so this matches). */
    val FrostBlur = 26.dp
    /** Grain on the acrylic sheet, as an opacity over the whole screen. */
    const val GRAIN_ALPHA = 0.05f
    /** The light pool at its centre, as an opacity of the text colour. */
    const val LIGHT_POOL_ALPHA = 0.07f

    // ----- bubble surfaces, as opacities of the text or background colour -----

    const val BUBBLE_FILL_ALPHA = 0.30f        // background colour, so it reads as a darker pane
    const val BUBBLE_EDGE_ALPHA = 0.20f
    const val PICKED_FILL_ALPHA = 0.16f        // text colour: the reveal light's touched fill
    const val PICKED_EDGE_ALPHA = 0.75f        // lit 1dp edge
    const val NEIGHBOUR_EDGE_ALPHA = 0.42f
    const val RING_ALPHA = 0.6f
    /** An empty spot's "+", as an opacity of the icon colour: present, but quieter than your apps. */
    const val ADD_ICON_ALPHA = 0.55f
    /** High contrast: solid sheet instead of acrylic. */
    const val SOLID_SHEET_ALPHA = 0.94f

    // ----- motion -----

    /** Bubbles grow out of the arrow this far apart, slot 1 first. */
    const val STAGGER_MS = 22L
    /** A springy grow with a small overshoot (about 8%), like the mockup's 240 + 120 ms settle. */
    const val BLOOM_DAMPING = 0.62f
    const val BLOOM_STIFFNESS = 520f
    /** The picked bubble lifting: quick, settles with no visible wobble. */
    const val LIFT_DAMPING = 0.85f
    const val LIFT_STIFFNESS = 700f
    /** The name under the arc swapping as your thumb moves to another bubble. */
    const val LABEL_SWAP_MS = 90
    /** The acrylic fades up over home. */
    const val FROST_IN_MS = 280
    /** Letting go somewhere empty: bubbles shrink back into the arrow, frost clears. */
    const val CLOSE_MS = 200
    /** Letting go on a bubble: it swells into the app opening while the frost clears. */
    const val LAUNCH_MS = 300
    const val LAUNCH_SCALE = 2.4f
    /** The bubble under your thumb lifts. */
    const val PICK_SCALE = 1.14f
    /** The arrow sinks a little while you hold, like a button pressed down. */
    const val HOLD_ARROW_SCALE = 0.9f
    /** The name's little rise as it appears (in dp, read through density). */
    val LabelRise = 8.dp

    // ----- hover header: the picked shortcut's name scrolling across the top -----

    /**
     * The scrolling name is see-through, like home's own scrolling text, so it
     * reads as a backdrop and the notification under it stays the thing to read.
     * Stronger than home's (0.11) because it sits on frosted acrylic.
     */
    const val HEADER_NAME_ALPHA = 0.3f
    /** Space between the scrolling name and the app's newest notification under it. */
    val PeekGap = 4.dp
    /** The newest notification wraps onto at most this many lines, then trails off with "…". */
    const val PEEK_MAX_LINES = 2
}
