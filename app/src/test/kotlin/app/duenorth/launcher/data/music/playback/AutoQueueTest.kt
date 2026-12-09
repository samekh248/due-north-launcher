package app.duenorth.launcher.data.music.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/** What Android Auto's "play this" queues, on plain data. */
class AutoQueueTest {

    private val songs = listOf("a", "b", "c", "d")

    @Test
    fun `start follows the tapped song when an earlier song can't play`() {
        val (kept, start) = AutoQueue.keepPlayable(songs, start = 2) { it != "b" }
        assertEquals(listOf("a", "c", "d"), kept)
        assertEquals("c", kept[start])
    }

    @Test
    fun `start never points past the end when songs drop out`() {
        // The old code kept index 3 for a two-song queue, which Media3 refuses.
        val (kept, start) = AutoQueue.keepPlayable(songs, start = 3) { it == "a" || it == "d" }
        assertEquals(listOf("a", "d"), kept)
        assertEquals("d", kept[start])
    }

    @Test
    fun `an unplayable tapped song starts on the next one that plays`() {
        val (kept, start) = AutoQueue.keepPlayable(songs, start = 1) { it != "b" }
        assertEquals("c", kept[start])
    }

    @Test
    fun `wraps to the first song when nothing after the tap can play`() {
        val (kept, start) = AutoQueue.keepPlayable(songs, start = 2) { it == "a" }
        assertEquals(listOf("a"), kept)
        assertEquals(0, start)
    }

    @Test
    fun `nothing playable gives an empty queue`() {
        val (kept, start) = AutoQueue.keepPlayable(songs, start = 0) { false }
        assertEquals(emptyList<String>(), kept)
        assertEquals(0, start)
    }

    private val playlists = listOf("most played", "Road Trip", "sunday morning")

    @Test
    fun `a playlist's name finds it, however it was said`() {
        assertEquals(1, AutoQueue.matchPlaylist("road trip", playlists, loose = false))
        assertEquals(1, AutoQueue.matchPlaylist("My Road Trip playlist", playlists, loose = false))
        assertEquals(1, AutoQueue.matchPlaylist("the  road trip", playlists, loose = false))
    }

    @Test
    fun `part of a name only counts when loose`() {
        assertEquals(-1, AutoQueue.matchPlaylist("sunday", playlists, loose = false))
        assertEquals(2, AutoQueue.matchPlaylist("sunday", playlists, loose = true))
    }

    @Test
    fun `no match and blank queries find nothing`() {
        assertEquals(-1, AutoQueue.matchPlaylist("harbor & pine", playlists, loose = true))
        assertEquals(-1, AutoQueue.matchPlaylist("playlist", playlists, loose = true))
        assertEquals(-1, AutoQueue.matchPlaylist("", playlists, loose = true))
    }
}
