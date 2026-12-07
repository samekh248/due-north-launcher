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
    /** Pivot headers ("recent  artists  albums …"): gap between words. */
    val PivotGap = 22.dp
    val PivotRowHeight = 48.dp

    /** Album art sizes. */
    val ArtTiny = 52.dp       // mini player, song rows
    val ArtSmall = 108.dp     // "recently added" strip
    val ArtGrid = 160.dp      // albums grid (2 columns)
    val ArtAlbum = 196.dp     // album screen
    /** Now playing grows the art to fill the width, but never taller than this share of the space. */
    const val NowPlayingArtMaxFraction = 0.62f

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

    /** Queue rows. */
    val QueueRowHeight = 58.dp
    /** Swipe a queue row this far (fraction of its width) to remove it. */
    const val SwipeRemoveFraction = 0.4f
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
    /** The artist name drifts across behind now playing, there and back (Zune homage). */
    const val GHOST_DRIFT_MS = 38_000
    /** How long a skipped song's art takes to slide out / in. */
    const val ART_SWAP_MS = 320
    /** Mini player rising in when something starts playing. */
    const val MINI_PLAYER_MS = 260
    /** How far the drifting artist name travels. */
    val GhostDriftDistance = 320.dp
}

/*
 * Music text styles, derived from the shared roles so they follow the theme
 * (the light theme's heavier weights, right-hand alignment) automatically.
 */

/** Pivot headers: the 30sp section style. */
val DueNorthTypography.pivot: TextStyle get() = section

/** Album title on the album screen: 40sp Light. */
val DueNorthTypography.albumTitle: TextStyle
    get() = nowPlayingTitle.copy(fontSize = 40.sp, lineHeight = 43.sp, letterSpacing = (-1).sp)

/** Song title on now playing: 34sp Light. */
val DueNorthTypography.nowPlayingSong: TextStyle
    get() = nowPlayingTitle.copy(fontSize = 34.sp, lineHeight = 37.sp, letterSpacing = (-0.8).sp)

/** Secondary line under big titles (artist, album): 20sp Light. */
val DueNorthTypography.byline: TextStyle get() = switchWord.copy(fontWeight = itemNameSmall.fontWeight)

/** Album names under grid tiles: 18sp Light. */
val DueNorthTypography.tileName: TextStyle get() = itemNameSmall.copy(fontSize = 18.sp, lineHeight = 22.sp)

/** Letters in the jump grid: 32sp Light. */
val DueNorthTypography.jumpLetter: TextStyle get() = itemNameSmall.copy(fontSize = 32.sp, lineHeight = 36.sp)
