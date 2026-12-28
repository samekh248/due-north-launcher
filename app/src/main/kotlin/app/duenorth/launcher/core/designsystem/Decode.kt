package app.duenorth.launcher.core.designsystem

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation

/*
 * "Matrix text" (settings › look): home's words arrive in an alien script, then
 * turn into the real letters, roughly left to right.
 *
 *   0 ms     ﾒ ｦ ｱ ﾇ ﾐ      every letter is a flickering symbol   (DECODE_HOLD_MS)
 *   250 ms   m ｦ s ﾇ ﾐ      letters lock in, one by one           (DECODE_SETTLE_MS)
 *   460 ms   m u s i c      done. Each row starts a beat after the one above it
 *
 * This file is the timing (plain maths, unit-tested in DecodeTest). The drawing
 * is in components/DecodingText.kt.
 */
object Decode {
    /**
     * Mirrored half-width katakana, like the film's falling code, plus a few digits.
     * Nothing to bundle: Android's own Japanese font draws them, offline too.
     */
    const val GLYPHS = "ｦｱｳｴｵｶｷｹｺｻｼｽｾｿﾀﾂﾃﾅﾆﾇﾈﾊﾋﾎﾏﾐﾑﾒﾓﾔﾕﾗﾘﾜ012345789"

    /** How long the whole thing takes, down to the last row. */
    const val TOTAL_MS = DueNorthMotion.DECODE_ROW_STAGGER_MS * DueNorthMotion.ROW_STAGGER_MAX_INDEX +
        DueNorthMotion.DECODE_HOLD_MS + DueNorthMotion.DECODE_SETTLE_MS

    /** When (ms after the start) letter [index] of a [length]-letter text on row [row] turns real. */
    fun settlesAtMs(row: Int, index: Int, length: Int): Float {
        val rowStart = DueNorthMotion.DECODE_ROW_STAGGER_MS * row.coerceAtMost(DueNorthMotion.ROW_STAGGER_MAX_INDEX)
        val alongTheWord = if (length > 1) index / (length - 1f) else 0f
        // Mostly left to right, with enough luck mixed in that it doesn't look like a wipe.
        val order = alongTheWord * (1f - LUCK) + random(row, index, 0) * LUCK
        return rowStart + DueNorthMotion.DECODE_HOLD_MS + DueNorthMotion.DECODE_SETTLE_MS * order
    }

    /** The symbol standing in for letter [index] of [text] right now. Changes every DECODE_FLICKER_MS. */
    fun glyphAt(elapsedMs: Float, text: String, index: Int): Char {
        // Seeded by the words themselves, so a name and its status line show different symbols.
        val seed = text.hashCode()
        // Each letter flickers on its own beat, so a row shimmers instead of blinking.
        val beat = elapsedMs / DueNorthMotion.DECODE_FLICKER_MS + random(seed, index, 1)
        return GLYPHS[(random(seed, index, 2 + beat.toInt()) * GLYPHS.length).toInt().coerceAtMost(GLYPHS.lastIndex)]
    }

    /**
     * A repeatable "random" number from 0 up to 1: the same inputs always give the same
     * answer. That way nothing has to be remembered per letter between frames.
     */
    private fun random(seed: Int, index: Int, salt: Int): Float {
        var h = seed * 73_856_093 xor index * 19_349_663 xor salt * 83_492_791
        h = (h xor (h ushr 15)) * -2_048_144_789
        h = (h xor (h ushr 13)) * -1_028_477_387
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65_536f
    }

    /** How much of a letter's turn is luck rather than its place in the word. */
    private const val LUCK = 0.35f
}

/**
 * One clock shared by every word on home. Words read [elapsedMs] only while
 * drawing, so a frame of the effect redraws them without recomposing or measuring.
 */
@Stable
class DecodeClock internal constructor() {
    var elapsedMs by mutableFloatStateOf(0f)
        internal set

    val running: Boolean get() = elapsedMs < Decode.TOTAL_MS

    /** One brush for every symbol. Android's Paint is a plain drawing tool, cheap to reuse. */
    internal val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, GLYPH_WEIGHT, false)
    }

    private companion object {
        /** Light, to sit with the names (Outfit Light). */
        const val GLYPH_WEIGHT = 300
    }
}

/** A row's place in the effect: which clock it follows, and its turn (0 = top row). */
data class RowDecode(val clock: DecodeClock, val row: Int)

/**
 * Starts the effect each time home shows up: launching, coming back from an app or
 * another screen, unlocking, switching modes. Null when it's [enabled] = false or
 * motion is reduced: words then draw as plain text.
 */
@Composable
fun rememberDecodeClock(enabled: Boolean): DecodeClock? {
    val active = enabled && DueNorthTheme.motion.fullMotion
    val clock = remember { DecodeClock() }
    // The Activity's lifecycle, not this screen's: moving between our own screens
    // rebuilds home (so it starts over anyway), and must not reset it on its way out.
    val owner = LocalActivity.current as? LifecycleOwner ?: LocalLifecycleOwner.current
    LaunchedEffect(active, owner) {
        if (!active) return@LaunchedEffect
        // STARTED = visible. The block starts when home becomes visible and is cancelled when it no longer is.
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                animate(0f, Decode.TOTAL_MS.toFloat(), animationSpec = tween(Decode.TOTAL_MS, easing = LinearEasing)) { ms, _ ->
                    clock.elapsedMs = ms
                }
                awaitCancellation()
            } finally {
                // Hidden now: rewind, so the first frame next time is already symbols (no flash of words).
                clock.elapsedMs = 0f
            }
        }
    }
    return clock.takeIf { active }
}
