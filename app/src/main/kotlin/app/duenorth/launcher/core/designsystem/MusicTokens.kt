package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens for the music screens (mockups: "Music · Round 1").
 * Kept in their own file so the music feature can grow without touching the
 * home/settings tokens.
 */
object MusicLayout {
    /**
     * Pivot headers. Two sizes:
     *   the hub      home  artists  albums …        44sp, runs off the edge (panorama)
     *   now playing  now playing  up next  lyrics   30sp
     */
    val PivotGap = 22.dp
    val PivotRowHeight = 48.dp
    val PivotLargeGap = 28.dp
    val PivotLargeRowHeight = 64.dp

    /** Album art sizes. */
    val ArtTiny = 52.dp       // mini player, song rows
    val ArtSmall = 108.dp     // "recently added" strip
    val ArtGrid = 160.dp      // albums grid (2 columns)
    val ArtAlbum = 196.dp     // album screen

    /** Corner radius = art size × this (rounded squares, like the mockups). */
    const val ArtCornerFraction = 0.14f

    /** Letter tiles in the A–Z lists, and the jump grid behind them. */
    val LetterTile = 44.dp
    val LetterTileRadius = 10.dp
    val LetterTileStroke = 1.5.dp
    val JumpCell = 72.dp
    val JumpGap = 10.dp
    const val JumpColumns = 4

    /** Mini player at the bottom of music screens. */
    val MiniPlayerHeight = 76.dp
    val MiniPlayButton = 52.dp
    val ProgressHairline = 2.dp

    /** Now playing scrubber. */
    val ScrubTrack = 3.dp
    /** The part still to play: stronger than other faint lines, because a cover is behind half of it. */
    const val ScrubTrackAlpha = 0.4f
    val ScrubThumb = 14.dp
    val ScrubTouchHeight = 32.dp
    val PlayButtonLarge = 72.dp
    val ControlGlyph = 24.dp
    val PlayGlyph = 28.dp

    /** Opacity of the text colour for tracks, hairlines and dim letters. */
    const val FaintAlpha = 0.16f
    /** Opacity of the text colour behind art that hasn't loaded (or has none). */
    const val PlaceholderAlpha = 0.08f
    /** Opacity of the jump grid's backdrop over the list. */
    const val ScrimAlpha = 0.94f

    /** The playlist picker's list scrolls past this height. */
    val PickerMaxHeight = 320.dp

    /** Lyrics: space between lines, and how far ahead of the current line the list keeps it. */
    val LyricGap = 14.dp
    val LyricFocusOffset = 96.dp

    /** Queue rows: a small cover ([ArtTiny]), title and artist. */
    val QueueRowHeight = 68.dp
    /** The drag handle on each queue row. */
    val GripGlyph = 22.dp
    /** "clear" beside the up next label: a small word with a full-size touch area. */
    val SmallTapHeight = 44.dp
    val SmallTapPaddingX = 8.dp
    val SmallTapPaddingY = 12.dp

    /**
     * Big art is decoded at least this large: a phone's full width, so one picture serves the
     * album screen and now playing, and doesn't reload while it grows from one size to another.
     */
    val LargeArtMinDecode = 440.dp

    /**
     * Gaps between things in a row:
     *   [art] ←ArtTextGap→ title      (mini player, queue header, album strips)
     *   [art] ←SongRowGap→ title      (song rows: a touch roomier)
     */
    val ArtTextGap = 14.dp
    val SongRowGap = 16.dp
    /** Song rows on the album screen: the track number column, and the "playing" glyph in it. */
    val TrackNumberWidth = 22.dp
    val PlayingGlyph = 16.dp

    /** Space above and below each A–Z letter tile. */
    val LetterTileTop = 12.dp
    val LetterTileBottom = 4.dp
    /** The jump grid's letter cells. */
    val JumpCellRadius = 14.dp

    /**
     * Action words ("play", "shuffle"). The main one gets a ring:
     *
     *   ( ▶ play )   shuffle   queue
     *   ←ActionRowGap→
     */
    val ActionHeight = 48.dp
    val ActionRadius = 24.dp
    val ActionPaddingStart = 14.dp
    val ActionPaddingEnd = 18.dp
    /** Unringed action words and switch words: just enough to keep the ripple off the letters. */
    val ActionPaddingBare = 2.dp
    val ActionGap = 10.dp
    val ActionGlyphRinged = 18.dp
    val ActionGlyph = 22.dp
    val SwitchWordGap = 6.dp
    /** A row of action words under a header, and the space above and below it. */
    val ActionRowGap = 22.dp
    val ActionRowPadding = 14.dp
    val ActionRowPaddingCompact = 8.dp

    /** Sideways strips of album tiles, and the albums grid. */
    val StripGap = 14.dp
    val StripPaddingY = 6.dp
    val GridGapX = 16.dp
    val GridGapY = 20.dp
    /** Between an album tile's art and its name. */
    val TileTextGap = 8.dp

    /** Album and artist screens: art → title, and title → status line. */
    val HeaderArtGap = 18.dp
    val HeaderStatusGap = 4.dp

    /** First run: heading → explanation, and explanation → the choices. */
    val FirstRunTextGap = 10.dp
    val FirstRunChoicesGap = 24.dp

    /** Downloads: the offline mode block. */
    val OfflineBlockPaddingY = 10.dp

    /** Playlist picker rows: name ←→ song count. */
    val PickerRowGap = 12.dp

    /**
     * Now playing (the whole cover), top to bottom:
     *
     *   ┌──────────────────────────┐     ← the very top of the screen, behind the status bar
     *   │          cover           │       the whole square, edge to edge (coverSide())
     *   ━━━━━━━●━━━━━━━━━━━━━━━━━━━━     ← its bottom edge is the seek bar
     *   1:32                   -2:36     ↕ CoverToPivots (the times sit in this gap)
     *   now playing  up next  lyrics (←) ← pivots, level with the arrow (PlayerPivotRowHeight)
     *                                    ↕ PivotsToMeta
     *   title / artist · album / status  ← at least NowPlayingMetaHeight, so a two-line
     *                                      title doesn't push the buttons down
     *                                    ↕ NowPlayingControlsGap
     *   ⏮  ( ▶ )  ⏭                      ← ControlsGap between buttons
     *                                    ↕ NowPlayingSwitchesGap
     *   shuffle off  repeat off          ← SwitchRowGap (one-handed: beside the arrow instead)
     *                                    ↕ NowPlayingBottom
     */
    /** The cover never takes more of the screen's height than this (it matters on wide screens). */
    const val CoverMaxHeightShare = 0.5f
    val CoverToPivots = 50.dp
    val PlayerPivotRowHeight = 50.dp // the arrow's circle, so the words line up with it
    /** The pivot words dissolve over this width before they reach the arrow. */
    val PivotFade = 48.dp
    val PivotsToMeta = 18.dp
    /**
     * The clock and battery sit on top of the cover. The theme's background colour fades
     * down behind them, from this opacity to nothing, over this many status bar heights.
     */
    const val CoverScrimAlpha = 0.6f
    const val CoverScrimReach = 1.6f
    val NowPlayingMetaHeight = 140.dp
    val NowPlayingTitleGap = 4.dp
    val NowPlayingControlsGap = 28.dp
    val NowPlayingSwitchesGap = 26.dp
    val NowPlayingBottom = 8.dp
    val ControlsGap = 36.dp
    val SwitchRowGap = 24.dp
}

/**
 * The little equaliser on home's music row while a song plays:
 *
 *   ▌ ▐ ▌ ▐ ▌   5 bars, accent colour, bouncing out of step;
 *               paused, they settle to a still, low skyline.
 */
object Waveform {
    const val BARS = 5
    val BarWidth = 3.dp
    /** Shortest a bar gets, as a share of the slot's height. */
    const val MIN_FRACTION = 0.18f
    /** One full loop of the bounce. Every bar's speed is a whole multiple, so it loops seamlessly. */
    const val LOOP_MS = 1_600
    /** The outer bars are drawn a little fainter, for depth. */
    const val OUTER_ALPHA = 0.6f
}

object MusicMotion {
    /** The A–Z jump grid fading in over the list, and away again. */
    const val JUMP_GRID_IN_MS = 160
    const val JUMP_GRID_OUT_MS = 110
    /** The artist name drifts across behind now playing, there and back (Zune homage). */
    const val GHOST_DRIFT_MS = 38_000
    /** How long a skipped song's art takes to slide out / in. */
    const val ART_SWAP_MS = 320
    /** Mini player rising in when something starts playing. */
    const val MINI_PLAYER_MS = 260
    /** How far the drifting artist name travels. */
    val GhostDriftDistance = 320.dp

    /**
     * Panorama parallax: as you swipe between pivots, four layers move at four
     * speeds, so the hub reads as one long strip seen from a moving camera.
     *
     *   music (title)        ←            24dp per section   (slowest: far away)
     *   ghost word           ←←           64dp per section
     *   pivot words          ←←←          one word per section
     *   content              ←←←←         a whole screen per section (nearest)
     *
     * They follow your finger. Reduce motion: none of them move; sections cross-fade.
     */
    val PanoramaTitleStep = 24.dp
    val PanoramaGhostStep = 64.dp
    /**
     * Swiping the cover: let go past this share of its width (or flick faster than
     * this many dp per second) to change song. Less than that springs back.
     */
    const val COVER_SKIP_FRACTION = 0.25f
    val CoverFlick = 500.dp
    /** With no song on that side, the cover only gives this much under your finger. */
    const val COVER_RESISTANCE = 0.3f
    /** Skipping: the cover moves a whole width, while the title trails it by this much (parallax). */
    val TitleTrail = 160.dp
}

/*
 * Music text styles, derived from the shared roles so they follow the theme
 * (the light theme's heavier weights, right-hand alignment) automatically.
 */

/** Pivot headers: the 30sp section style (now playing). */
val DueNorthTypography.pivot: TextStyle get() = section

/** The hub's pivot headers: 44sp Light, big enough to run off the edge (panorama). */
val DueNorthTypography.pivotLarge: TextStyle
    get() = section.copy(fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1.5).sp)

/** Album title on the album screen: 40sp Light. */
val DueNorthTypography.albumTitle: TextStyle
    get() = nowPlayingTitle.copy(fontSize = 40.sp, lineHeight = 43.sp, letterSpacing = (-1).sp)

/** Song title on now playing: 42sp Light. */
val DueNorthTypography.nowPlayingSong: TextStyle
    get() = nowPlayingTitle.copy(fontSize = 42.sp, lineHeight = 46.sp, letterSpacing = (-1.05).sp)

/** Secondary line under big titles (artist, album): 20sp Light. */
val DueNorthTypography.byline: TextStyle get() = switchWord.copy(fontWeight = itemNameSmall.fontWeight)

/** Album names under grid tiles: 18sp Light. */
val DueNorthTypography.tileName: TextStyle get() = itemNameSmall.copy(fontSize = 18.sp, lineHeight = 22.sp)

/** Switch words under the player ("shuffle on"): the status style at 15sp. */
val DueNorthTypography.switchWordSmall: TextStyle get() = status.copy(fontSize = 15.sp)

/** Letters in the jump grid: 32sp Light. */
val DueNorthTypography.jumpLetter: TextStyle get() = itemNameSmall.copy(fontSize = 32.sp, lineHeight = 36.sp)
