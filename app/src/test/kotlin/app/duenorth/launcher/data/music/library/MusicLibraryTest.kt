package app.duenorth.launcher.data.music.library

import app.duenorth.launcher.data.music.playback.PlayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The library's grouping and sorting rules, checked on plain data (no phone needed). */
class MusicLibraryTest {

    private fun song(title: String, artist: String, album: String, track: Int = 0, disc: Int = 1, albumArtist: String = artist) =
        Song(
            id = "content://media/$title",
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            durationMs = 60_000,
            track = track,
            disc = disc,
            artworkKey = "",
        )

    @Test
    fun `album tracks are ordered by disc then track number`() {
        val library = MusicLibrary.from(
            listOf(
                song("c", "harbor", "road", track = 1, disc = 2),
                song("b", "harbor", "road", track = 2),
                song("a", "harbor", "road", track = 1),
            ),
        )
        assertEquals(listOf("a", "b", "c"), library.albums.single().songs.map { it.title })
    }

    @Test
    fun `a leading the is ignored when sorting and grouping`() {
        val library = MusicLibrary.from(
            listOf(song("x", "The Quiet Hours", "a"), song("y", "marlow", "b"), song("z", "vela", "c")),
        )
        assertEquals(listOf("marlow", "The Quiet Hours", "vela"), library.artists.map { it.name })
        assertEquals(listOf('m', 'q', 'v'), library.artistSections.map { it.letter })
    }

    @Test
    fun `digits and symbols go under hash, first`() {
        val sections = MusicLibrary.from(listOf(song("99 problems", "a", "x"), song("after", "a", "x"))).songSections
        assertEquals(listOf('#', 'a'), sections.map { it.letter })
    }

    @Test
    fun `compilations stay one album and every singer is an artist`() {
        val library = MusicLibrary.from(
            listOf(
                song("one", "vela", "summer mix", albumArtist = "various"),
                song("two", "marlow", "summer mix", albumArtist = "various"),
            ),
        )
        assertEquals(1, library.albums.size)
        assertEquals(2, library.artists.size)
        assertNotNull(library.artist("VELA"))
        assertEquals(1, library.artist("vela")!!.albums.size)
    }

    @Test
    fun `durations read the way people say them`() {
        assertEquals("48 min", formatLongDuration(48 * 60_000L))
        assertEquals("3 h 12 min", formatLongDuration((3 * 60 + 12) * 60_000L))
        assertEquals("4:05", formatTrackTime(245_000))
        assertEquals("1:02:09", formatTrackTime(3_729_000))
    }

    @Test
    fun `live position extrapolates only while playing, within the song`() {
        val playing = PlayerState(isPlaying = true, positionMs = 10_000, sampledAtMs = 1_000, durationMs = 12_000)
        assertEquals(11_500, playing.livePositionMs(nowMs = 2_500))
        assertEquals(12_000, playing.livePositionMs(nowMs = 60_000)) // never past the end
        assertEquals(10_000, playing.copy(isPlaying = false).livePositionMs(nowMs = 60_000))
    }
}
