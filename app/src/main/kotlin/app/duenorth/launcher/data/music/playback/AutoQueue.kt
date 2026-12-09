package app.duenorth.launcher.data.music.playback

/**
 * The plain-data decisions behind "play this" from Android Auto, kept apart
 * from Media3 so they can be unit tested (see AutoQueueTest).
 */
internal object AutoQueue {

    /**
     * Drops the songs that can't play right now (a Plex song with no
     * connection and no download), and works out where the tapped song
     * ended up in what's left.
     *
     *   tapped ▼
     *   [ a  b  c  d ]      b can't play (offline Plex)
     *   [ a     c  d ]      start moves from 2 to 1, still on c
     *
     * If the tapped song itself can't play, start on the next one that can
     * (or the first, if none after it can). Returns an empty list when
     * nothing at all can play.
     */
    fun <T> keepPlayable(items: List<T>, start: Int, canPlay: (T) -> Boolean): Pair<List<T>, Int> {
        val kept = ArrayList<T>(items.size)
        var newStart = -1
        items.forEachIndexed { i, item ->
            if (canPlay(item)) {
                if (newStart == -1 && i >= start) newStart = kept.size
                kept += item
            }
        }
        return kept to if (newStart == -1 || newStart >= kept.size) 0 else newStart
    }

    /**
     * Which playlist a spoken or typed name means, or -1 for none.
     *
     * "road trip", "Road Trip playlist" and "my road trip" all mean the
     * playlist called "road trip". With [loose] (the request said it was a
     * playlist, or nothing else matched), a name that holds every spoken word
     * also counts: "trip" finds "road trip".
     */
    fun matchPlaylist(query: String, names: List<String>, loose: Boolean): Int {
        val wanted = normalise(query)
        if (wanted.isEmpty()) return -1
        val normalised = names.map(::normalise)
        normalised.indexOf(wanted).let { if (it >= 0) return it }
        if (!loose) return -1
        val words = wanted.split(' ')
        return normalised.indexOfFirst { name -> name.isNotEmpty() && words.all { it in name } }
    }

    /** Lowercase, single spaces, without the filler words people add when they say a playlist's name. */
    private fun normalise(text: String): String {
        val words = text.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        if (words.firstOrNull() in LEADING_FILLER) words.removeAt(0)
        if (words.lastOrNull() == "playlist") words.removeAt(words.lastIndex)
        return words.joinToString(" ")
    }

    private val LEADING_FILLER = setOf("my", "the")
}
