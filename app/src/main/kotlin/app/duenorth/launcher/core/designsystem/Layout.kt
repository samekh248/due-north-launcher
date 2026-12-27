package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.unit.dp

/**
 * Layout tokens: where things sit in the shell, measured from the Round 7
 * mockups (412 × 915 dp).
 *
 * The mockups have no status bar, so their "top: 36px" includes ~24dp of
 * pretend status bar. On the phone we measure from just below the real status
 * bar instead, so every mockup `top` value here is `mockup − 24`.
 *
 *   ┌──────────────────────────────────┐
 *   │ status bar (real inset)          │
 *   │  12 ─ title (not on home)        │
 *   │  12 ─ scrolling text (home only) │
 *   │  88 ─ ghost word (behind)        │
 *   │ 114 ─            (→) arrow       │ ← now playing's content starts here
 *   │ 120 ─ section label              │
 *   │ 176 ─ content (rows)             │
 *   │ ...                              │
 *   └──────────────────────────────────┘ ← well runs to the screen's bottom edge
 *                                           (rows stop above the gesture bar)
 */
object DueNorthLayout {
    // Shell chrome, measured from below the status bar.
    val TitleTop = 12.dp
    val TitleStart = 20.dp
    val GhostTop = 88.dp
    val GhostStart = 18.dp
    /**
     * Your scrolling text on home: a 120sp line, like the ghost word, set high
     * enough that only its lowest strokes (the tails of g, y, p) dip into the
     * tops of the day word's tall letters (d, t). A slight overlap, Metro style.
     *
     *    12 ┌ scrolling text line (120) ┐
     *    88 │        ┌ ghost line (120) │ ← 44dp of the two line boxes overlap,
     *   132 └────────│──────────────────┘   mostly empty space above lowercase letters
     *   208          └
     */
    val MarqueeTop = 12.dp
    /** Space between the end of your scrolling text and its start coming round again (about two letters). */
    val MarqueeGap = 96.dp
    /**
     * Empty room kept under the big Outfit lines (title, day word, scrolling
     * text), as a fraction of their font size. Their line height equals the
     * font size but the tails of g, y, p reach about 6% lower; a quarter
     * leaves comfortable headroom. See descenderRoom() in DueNorthShell.kt.
     */
    const val DescenderRoom = 0.25f
    val SectionTop = 120.dp
    val SectionStart = 24.dp
    val ArrowTop = 114.dp
    val ArrowEnd = 22.dp
    /** One-handed: the arrow sits this far above the gesture bar, 22dp in from its side. */
    val ArrowBottom = 24.dp

    /** App icons in the all apps list (an adaptive icon's glyph fills about two thirds). */
    val AppIcon = 32.dp
    /** Home's music row while something plays: the small controls at the row's end. */
    val MiniControl = 48.dp
    /** settings › home › messaging apps: width of the "1 2 3" column, and the gap between parts of a row. */
    val PickerNumber = 14.dp
    val PickerGap = 12.dp
    val MiniGlyph = 20.dp
    /** One-handed: clear space between the last row and the top of the arrow. */
    val ArrowGap = 32.dp
    val ContentTop = 176.dp
    /** Now playing has no title, so it starts level with the arrow: its pivots share that line. */
    val HeaderTop = ArrowTop
    /** ...and its ghost word sits higher, above the pivots. */
    val GhostTopRaised = 6.dp

    // The circled arrow.
    val ArrowCircle = 50.dp
    val ArrowStroke = 2.dp
    val ArrowGlyph = 22.dp

    /** Minimum size of anything you can tap (spec: 60dp bottom buttons). */
    val TapTarget = 60.dp

    // Rows: content is inset 24dp, each row adds 4dp more (mockup: padding 16px 24px + 7px 4px).
    val ContentPadding = 24.dp
    val ContentPaddingTop = 16.dp
    val ContentPaddingBottom = 24.dp
    val RowInset = 4.dp
    val RowPaddingVertical = 7.dp
    val IconSize = 28.dp
    val IconGap = 18.dp
    /** Space between a row's name and a small glyph that sits right after it (messages' unfold chevron). */
    val NameGlyphGap = 8.dp
    val RowMinHeight = 56.dp
    val CompactRowMinHeight = 50.dp
    val SettingRowPaddingVertical = 10.dp
    /**
     * settings: the clear space between one section and the next. A hairline
     * sits in the middle of it, so each group reads as its own block.
     *
     *   high contrast ................ on
     *                                          ┐
     *   ───────────────────────────────         │ SectionGap
     *                                          ┘
     *   BACKUP                                    ← SectionLabel
     */
    val SectionGap = 36.dp
    val Hairline = 1.dp
    /** Settings: a sub-group title ("accent") and the space between its controls. */
    val SubGroupGap = 8.dp

    /** Colour swatches: the dot, the ring round the picked one, and the tap area round each. */
    val Swatch = 34.dp
    val SwatchRing = 2.dp
    val SwatchRingGap = 3.dp
    val SwatchTouch = 46.dp
    /** The custom colour picker: the shade square, the hue bar, their thumbs and the preview dot. */
    val PickerPanelHeight = 150.dp
    val PickerHueHeight = 22.dp
    val PickerThumb = 24.dp
    val PickerThumbStroke = 2.dp
    val PickerCorner = 12.dp
    val PickerPadding = 16.dp
    val PickerGapInside = 14.dp
    val PickerPreview = 40.dp

    /** Space above / below a small-caps label ("MODE", "A"). */
    val LabelTop = 18.dp
    val LabelBottom = 4.dp
    /** Gap between words in a pick-one row ("dark   light"). */
    val ChoiceGap = 24.dp

    // Toggle switch (settings): a pill track with a round thumb that slides to the end when on.
    val SwitchWidth = 46.dp
    val SwitchHeight = 28.dp
    val SwitchThumb = 20.dp
    val SwitchStroke = 1.5.dp
    val ChoiceMinHeight = 48.dp

    /** Vertical gap between stacked blocks (now playing, about). */
    val StackGap = 18.dp
    /** Gap between player controls. */
    val ControlGap = 28.dp

    /** Content fades out over this distance where it scrolls under the chrome / off the well. */
    val EdgeFade = 20.dp

    /** Frosted glass blur radius (spec: blur 26). */
    val GlassBlur = 26.dp

    /**
     * Strength of the frosted grain on the glass, 0–1 (0.04 was barely visible on the phone).
     * Acrylic concept A raised it from 0.12 so the grain reads as a material, not as dither.
     */
    const val GlassNoise = 0.16f

    /**
     * Acrylic's luminosity layer, 0–1: how far the glass pulls everything behind
     * it towards one even brightness (DueNorthColors.glassLuminance). Colour
     * survives, but a bright glow no longer washes out the text above it.
     * WinUI calls this TintLuminosityOpacity.
     */
    const val GlassLuminosity = 0.45f

    // Reveal light (concept B): how far the light reaches from the finger, the
    // row shape it lights, and the width of the lit edge.
    val RevealRadius = 140.dp
    val RevealCorner = 14.dp
    val RevealEdge = 1.dp

    /**
     * Text fields: a rounded pane of frosted glass round the words.
     *
     *   ╭──────────────────────────╮  ← FieldCorner, 1dp edge
     *   │ search…                  │  ← FieldPaddingX / FieldPaddingY inside
     *   ╰──────────────────────────╯
     */
    val FieldCorner = 14.dp
    val FieldPaddingX = 14.dp
    val FieldPaddingY = 8.dp
    val FieldEdge = 1.dp
    /** The same fine grain as the glass, faint, so the pane reads as frosted rather than flat grey. */
    const val FIELD_GRAIN_ALPHA = 0.06f
}
