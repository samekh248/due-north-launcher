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
    val durationMs: Long get() = songs.sumOf { it.durationMs }
    /** Newest file on the album: its "added" date. */
    val addedAtSec: Long get() = songs.maxOf { it.addedAtSec }
}

@Immutable
data class Artist(
    val name: String,
    val albums: List<Album>,
    val songs: List<Song>,
)

/** One A–Z section of a list ("a", "b", … "#"). */
@Immutable
data class LetterSection<T>(val letter: Char, val items: List<T>)

/**
 * The whole library, already grouped and sorted, built once per scan. Lists
 * are pre-sorted here (not in the UI) so scrolling never sorts anything.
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

    val songSections: List<LetterSection<Song>> = songs.groupIntoSections { it.title }
    val artistSections: List<LetterSection<Artist>> = artists.groupIntoSections { it.name }

    private val albumsById = albums.associateBy { it.id }
    private val songsById = songs.associateBy { it.id }
    private val artistsByName = artists.associateBy { it.name.lowercase() }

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
    fun song(id: String): Song? = songsById[id]
    fun artist(name: String): Artist? = artistsByName[name.lowercase()]

    companion object {
        val Empty = MusicLibrary(emptyList(), emptyList(), emptyList())

        /** Groups raw songs into albums and artists, everything sorted A–Z. */
        fun from(songs: List<Song>): MusicLibrary {
            val sortedSongs = songs.sortedWith(compareBy(SortKey) { it.title })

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
                .sortedWith(compareBy(SortKey) { it.title })

            val artists = songs
                .groupBy { it.artist.lowercase() }
                .map { (_, tracks) ->
                    val name = tracks.first().artist
                    Artist(
                        name = name,
                        // An artist's albums: every album holding one of their songs, newest first.
                        albums = albums.filter { album -> album.songs.any { it.artist.equals(name, ignoreCase = true) } }
                            .sortedByDescending { it.year },
                        songs = tracks.sortedWith(compareBy(SortKey) { it.title }),
                    )
                }
                .sortedWith(compareBy(SortKey) { it.name })

            return MusicLibrary(sortedSongs, albums, artists)
        }

        fun albumId(albumArtist: String, album: String): String = "${albumArtist.lowercase()}\u0000${album.lowercase()}"
    }
}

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
