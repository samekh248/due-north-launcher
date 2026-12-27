package app.duenorth.launcher.data.music.library

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlinx.serialization.Serializable

/*
 * The music library as plain data. No Android types in here, so the grouping
 * and sorting rules below can be unit-tested on the JVM (see MusicLibraryTest).
 *
 *   Song  ── one audio file
 *   Album ── songs that share an album title + album artist
 *   Artist── albums and songs that share an artist name
 */

/** What a song shows when its file doesn't name an artist or album (from any source). */
const val UNKNOWN_ARTIST = "unknown artist"
const val UNKNOWN_ALBUM = "unknown album"

/** One playable audio file. Everything the UI and the player need, nothing more. */
@Immutable
@Serializable
data class Song(
    /**
     * Stable id = the file's content:// URI as a string. It doubles as the
     * Media3 mediaId, so the player can turn it straight back into a URI.
     */
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    /** Who the album belongs to. Falls back to [artist] when the file doesn't say. */
    val albumArtist: String,
    val durationMs: Long,
    /** Track number on its disc (1-based), or 0 when unknown. */
    val track: Int = 0,
    val disc: Int = 1,
    val year: Int = 0,
    /** When the file arrived on the phone (seconds since 1970). Drives "recently added". */
    val addedAtSec: Long = 0,
    /** Key for [ArtworkLoader]: which picture to show for this song. */
    val artworkKey: String,
    /**
     * For Plex songs (id "plex:…"): the file's path on the server, which
     * PlexAccount turns into a stream URL. Empty for songs on the phone.
     */
    val remotePath: String = "",
) {
    val isPlex: Boolean get() = id.startsWith(PLEX_ID_PREFIX)

    /**
     * Title + artist + album, lowercased. Two songs with the same key are
     * "the same song" from different places (the phone and Plex): the
     * library keeps only one of them (see LibraryRepository.merge).
     */
    val sameSongKey: String get() = "${title.lowercase()}\u0000${artist.lowercase()}\u0000${album.lowercase()}"

    companion object {
        const val PLEX_ID_PREFIX = "plex:"
    }
}

@Immutable
data class Album(
    /** albumArtist + title, lowercased: unique and stable across rescans. */
    val id: String,
    val title: String,
    val artist: String,
    val year: Int,
    val songs: List<Song>,
    val artworkKey: String,
) {
    // Worked out once when the album is built (not on every read): the
    // "recently added" sort reads addedAtSec thousands of times.
    val durationMs: Long = songs.sumOf { it.durationMs }
    /** Newest file on the album: its "added" date. */
    val addedAtSec: Long = songs.maxOfOrNull { it.addedAtSec } ?: 0
}

@Immutable
data class Artist(
    val name: String,
    /** Every album with one of their songs on it, newest first. */
    val albums: List<Album>,
    /** Their songs in the order of [albums], each album in track order (so "play all" plays album by album). */
    val songs: List<Song>,
)

/** One A–Z section of a list ("a", "b", … "#"). */
@Immutable
data class LetterSection<T>(val letter: Char, val items: List<T>)

/**
 * The whole library, already grouped and sorted, built once per scan on a
 * background thread. Everything a screen might need is worked out here (not
 * in the UI), so opening a screen or scrolling never sorts anything.
 */
@Immutable
data class MusicLibrary(
    val songs: List<Song>,
    val albums: List<Album>,
    val artists: List<Artist>,
) {
    val isEmpty: Boolean get() = songs.isEmpty()
    val totalDurationMs: Long = songs.sumOf { it.durationMs }

    /** The 12 most recently added albums, newest first. */
    val recentlyAdded: List<Album> = albums.sortedByDescending { it.addedAtSec }.take(12)

    /** The newest songs, newest first (the recent pivot's "newest songs"). */
    val newestSongs: List<Song> = songs.sortedByDescending { it.addedAtSec }.take(NEWEST_SONGS)

    val songSections: List<LetterSection<Song>> = songs.groupIntoSections { it.title }
    val artistSections: List<LetterSection<Artist>> = artists.groupIntoSections { it.name }

    private val albumsById = albums.associateBy { it.id }
    /** Song id → its position in [songs]. Answers both song(id) and indexOf(id). */
    private val songIndexById: Map<String, Int> = HashMap<String, Int>(songs.size * 2).also { map ->
        songs.forEachIndexed { i, song -> map[song.id] = i }
    }
    private val artistsByName = artists.associateBy { it.name.lowercase() }
    // Built on first use only: most libraries never need it (see [sameSongAs]).
    private val songsBySameSongKey: Map<String, Song> by lazy { songs.associateBy { it.sameSongKey } }

    /** Songs whose title, artist or album contain every word of [query] (voice and car search). */
    fun search(query: String, limit: Int = 100): List<Song> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return songs.asSequence()
            .filter { s -> "${s.title} ${s.artist} ${s.album}".lowercase().let { text -> words.all { it in text } } }
            .take(limit)
            .toList()
    }

    fun album(id: String): Album? = albumsById[id]
    fun song(id: String): Song? = songIndexById[id]?.let(songs::get)
    fun artist(name: String): Artist? = artistsByName[name.lowercase()]

    /**
     * This library's copy of [song], when the library holds it under another
     * id. A Plex playlist names Plex songs; when the phone has the same song,
     * the library kept the phone's copy instead, and this finds it.
     */
    fun sameSongAs(song: Song): Song? = song(song.id) ?: songsBySameSongKey[song.sameSongKey]

    /** Where a song sits in [songs] (for "play from here"), or -1. */
    fun indexOf(songId: String): Int = songIndexById[songId] ?: -1

    companion object {
        val Empty = MusicLibrary(emptyList(), emptyList(), emptyList())

        /** How many songs "newest songs" shows. */
        const val NEWEST_SONGS = 20

        /**
         * Groups raw songs into albums and artists, everything sorted A–Z.
         *
         * Built to stay fast with big (Plex) libraries of tens of thousands
         * of songs: every sort key is worked out once per item (not once per
         * comparison), and each artist's albums come from one pass over the
         * albums instead of searching all of them per artist.
         */
        fun from(songs: List<Song>): MusicLibrary {
            val sortedSongs = songs.sortedByName { it.title }

            val albums = songs
                .groupBy { albumId(it.albumArtist, it.album) }
                .map { (id, tracks) ->
                    val ordered = tracks.sortedWith(compareBy<Song>({ it.disc }, { it.track }).thenBy(SortKey) { it.title })
                    val first = ordered.first()
                    Album(
                        id = id,
                        title = first.album,
                        artist = first.albumArtist,
                        year = ordered.maxOf { it.year },
                        songs = ordered,
                        artworkKey = first.artworkKey,
                    )
                }
                .sortedByName { it.title }

            // Artist (lowercased) → every album holding one of their songs, in A–Z
            // album order, each paired with just their songs from it (on a
            // compilation, that's not the whole album).
            val albumsByArtist = HashMap<String, MutableList<Pair<Album, List<Song>>>>()
            for (album in albums) {
                album.songs.groupBy { it.artist.lowercase() }.forEach { (artist, theirSongs) ->
                    albumsByArtist.getOrPut(artist) { ArrayList() }.add(album to theirSongs)
                }
            }

            val artists = songs
                .groupBy { it.artist.lowercase() }
                .map { (key, tracks) ->
                    // Newest first. sortedBy is stable, so same-year albums stay A–Z.
                    val theirAlbums = albumsByArtist[key].orEmpty().sortedByDescending { (album, _) -> album.year }
                    Artist(
                        name = tracks.first().artist,
                        albums = theirAlbums.map { (album, _) -> album },
                        songs = theirAlbums.flatMap { (_, theirSongs) -> theirSongs },
                    )
                }
                .sortedByName { it.name }

            return MusicLibrary(sortedSongs, albums, artists)
        }

        fun albumId(albumArtist: String, album: String): String = "${albumArtist.lowercase()}\u0000${album.lowercase()}"
    }
}

/**
 * Sorts by [SortKey], working out each item's key once. (sortedWith(SortKey)
 * would rebuild both keys on every comparison: hundreds of thousands of
 * throwaway strings for a big library.)
 */
private inline fun <T> List<T>.sortedByName(crossinline name: (T) -> String): List<T> =
    map { SortKey.key(name(it)) to it }
        .sortedBy { it.first }
        .map { it.second }

/**
 * How names sort: case-insensitive, and a leading "the " is ignored, so
 * "The Quiet Hours" files under q. This is what people expect from a music
 * library (and what the A–Z jump grid relies on).
 */
object SortKey : Comparator<String> {
    override fun compare(a: String, b: String): Int = key(a).compareTo(key(b))

    fun key(name: String): String = name.trim().lowercase().removePrefix("the ")

    /** The A–Z section a name belongs to; digits and symbols go under '#'. */
    fun letter(name: String): Char {
        val c = key(name).firstOrNull() ?: return '#'
        return if (c in 'a'..'z') c else '#'
    }
}

/** Splits an already-sorted list into A–Z sections, '#' first. */
fun <T> List<T>.groupIntoSections(name: (T) -> String): List<LetterSection<T>> =
    groupBy { SortKey.letter(name(it)) }
        .toSortedMap(compareBy { if (it == '#') ' ' else it })
        .map { (letter, items) -> LetterSection(letter, items) }

/** "48 min" or "3 h 12 min". Lowercase, like everything user-visible. */
fun formatLongDuration(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}

/** "3:05" (or "1:02:09" for very long tracks). */
fun formatTrackTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000).toInt()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
}

/** "1 song" / "12 songs". */
fun songCount(n: Int): String = if (n == 1) "1 song" else "$n songs"

/** "1 album" / "3 albums". */
fun albumCount(n: Int): String = if (n == 1) "1 album" else "$n albums"

/**
 * The line under an album when it's listed on [artist]'s own page, where
 * repeating their name would say nothing new: "2024 · 12 songs". An album that
 * belongs to someone else (a compilation they sing on) says whose it is instead.
 */
fun albumDetailFor(artist: Artist, album: Album): String =
    if (album.artist.equals(artist.name, ignoreCase = true)) {
        listOfNotNull(album.year.takeIf { it > 0 }?.toString(), songCount(album.songs.size)).joinToString(" · ")
    } else {
        album.artist.lowercase()
    }
