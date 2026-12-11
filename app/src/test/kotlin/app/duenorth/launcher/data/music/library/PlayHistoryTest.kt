package app.duenorth.launcher.data.music.library

import org.junit.Assert.assertEquals
import org.junit.Test

/** The automatic playlists, worked out from play history on plain data. */
class PlayHistoryTest {

    private fun song(id: String, album: String = "road") =
        Song(id = id, title = id, artist = "harbor", album = album, albumArtist = "harbor", durationMs = 1_000, artworkKey = "")

    private val library = MusicLibrary.from(listOf(song("a"), song("b"), song("c", album = "sea")))

    @Test
    fun `most played sorts by count, ties by recency, and skips songs no longer on the phone`() {
        val plays = mapOf(
            "a" to PlayRecord(count = 2, lastPlayedSec = 10),
            "b" to PlayRecord(count = 5, lastPlayedSec = 1),
            "c" to PlayRecord(count = 2, lastPlayedSec = 20),
            "gone" to PlayRecord(count = 9, lastPlayedSec = 30),
        )
        assertEquals(listOf("b", "c", "a"), PlayHistory.mostPlayed(plays, library).map { it.id })
    }

    @Test
    fun `played lately lists each album once, newest first`() {
        val plays = mapOf(
            "a" to PlayRecord(1, lastPlayedSec = 30),
            "c" to PlayRecord(1, lastPlayedSec = 20),
            "b" to PlayRecord(1, lastPlayedSec = 10),
        )
        assertEquals(listOf("road", "sea"), PlayHistory.albumsPlayedLately(plays, library).map { it.title })
    }

    @Test
    fun `playlists used most score their songs' plays and leave out unplayed ones`() {
        val plays = mapOf(
            "a" to PlayRecord(count = 3, lastPlayedSec = 10),
            "b" to PlayRecord(count = 1, lastPlayedSec = 50),
            "c" to PlayRecord(count = 4, lastPlayedSec = 5),
        )
        val lists = listOf(
            "quiet" to listOf("b"),            // 1
            "road" to listOf("a", "c"),        // 7
            "mixed" to listOf("a", "b", "x"),  // 4, unknown songs ignored
            "new" to listOf("z"),              // never played
            "tie" to listOf("c"),              // 4, but played longer ago than mixed
        )
        assertEquals(listOf("road", "mixed", "tie", "quiet"), PlayHistory.playlistsUsedMost(lists, plays))
    }
}
