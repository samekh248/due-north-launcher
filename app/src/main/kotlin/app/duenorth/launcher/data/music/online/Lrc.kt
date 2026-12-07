package app.duenorth.launcher.data.music.online

import androidx.compose.runtime.Immutable

/** One line of lyrics. [timeMs] is when it's sung, or -1 for unsynced lyrics. */
@Immutable
data class LyricLine(val timeMs: Long, val text: String)

@Immutable
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {
    /** The line being sung at [positionMs] (the last one that has started), or -1 before the first. */
    fun lineAt(positionMs: Long): Int {
        if (!synced) return -1
        // Binary search: the songs can have a few hundred lines and this runs every frame.
        var low = 0
        var high = lines.lastIndex
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }
}

/**
 * Reads LRC, the plain-text format for synced lyrics:
 *
 *   [00:12.30] northern lights over the bay
 *   [00:17.85][01:42.10] and i'm almost home     ← one line, sung twice
 *   [ar: harbor & pine]                          ← a tag, ignored
 *
 * Pure Kotlin, so it's unit-tested on the JVM (LrcTest).
 */
object Lrc {
    private val stamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    fun parse(text: String): List<LyricLine> =
        text.lineSequence()
            .flatMap { raw ->
                val stamps = stamp.findAll(raw).toList()
                // Only stamps at the very start of the line count (lyrics can contain brackets).
                val leading = stamps.leadingStamps(raw)
                if (leading.isEmpty()) return@flatMap emptySequence()
                val words = raw.substring(leading.last().range.last + 1).trim()
                leading.asSequence().map { LyricLine(toMs(it), words) }
            }
            .sortedBy { it.timeMs }
            .toList()

    /** Plain (unsynced) lyrics, one line each, with blank runs squeezed to one. */
    fun plain(text: String): List<LyricLine> =
        text.lines().map { it.trim() }
            .fold(mutableListOf<String>()) { acc, line -> if (!(line.isEmpty() && acc.lastOrNull()?.isEmpty() == true)) acc += line; acc }
            .dropWhile { it.isEmpty() }
            .map { LyricLine(-1, it) }

    private fun toMs(match: MatchResult): Long {
        val (min, sec, frac) = match.destructured
        val fraction = when (frac.length) {
            0 -> 0
            1 -> frac.toInt() * 100
            2 -> frac.toInt() * 10
            else -> frac.take(3).toInt()
        }
        return min.toLong() * 60_000 + sec.toLong() * 1_000 + fraction
    }

    /** The stamps that sit back to back from the start of [line]. */
    private fun List<MatchResult>.leadingStamps(line: String): List<MatchResult> {
        val result = ArrayList<MatchResult>()
        var next = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        for (m in this) {
            if (m.range.first != next) break
            result += m
            next = m.range.last + 1
        }
        return result
    }
}
