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

    @Test
    fun `an artist's albums are newest first, and same-year albums stay a to z`() {
        val library = MusicLibrary.from(
            listOf(
                song("1", "vela", "zephyr").copy(year = 2020),
                song("2", "vela", "aurora").copy(year = 2020),
                song("3", "vela", "nova").copy(year = 2024),
                song("4", "marlow", "elsewhere"),
            ),
        )
        assertEquals(listOf("nova", "aurora", "zephyr"), library.artist("vela")!!.albums.map { it.title })
    }

    @Test
    fun `an artist's songs follow their albums, in track order, and leave out other singers`() {
        val library = MusicLibrary.from(
            listOf(
                song("b", "vela", "old", track = 1).copy(year = 2010),
                song("a", "vela", "old", track = 2).copy(year = 2010),
                song("d", "vela", "new", track = 1).copy(year = 2024),
                song("c", "vela", "new", track = 2).copy(year = 2024),
                song("guest", "vela", "summer mix", albumArtist = "various").copy(year = 2015),
                song("other", "marlow", "summer mix", albumArtist = "various").copy(year = 2015),
            ),
        )
        assertEquals(listOf("d", "c", "guest", "b", "a"), library.artist("vela")!!.songs.map { it.title })
    }

    @Test
    fun `an album on its artist's page shows year and songs, a compilation shows whose it is`() {
        val library = MusicLibrary.from(
            listOf(
                song("1", "vela", "nova").copy(year = 2024),
                song("2", "vela", "demos"),
                song("3", "vela", "summer mix", albumArtist = "Various"),
            ),
        )
        val vela = library.artist("vela")!!
        assertEquals(
            mapOf("nova" to "2024 · 1 song", "demos" to "1 song", "summer mix" to "various"),
            vela.albums.associate { it.title to albumDetailFor(vela, it) },
        )
    }

    @Test
    fun `songs can be found by id and by position`() {
        val library = MusicLibrary.from(listOf(song("b", "x", "y"), song("a", "x", "y")))
        assertEquals(0, library.indexOf("content://media/a"))
        assertEquals(1, library.indexOf("content://media/b"))
        assertEquals(-1, library.indexOf("nope"))
        assertEquals("b", library.song("content://media/b")!!.title)
    }

    @Test
    fun `newest songs come first`() {
        val library = MusicLibrary.from(
            listOf(song("old", "x", "y").copy(addedAtSec = 1), song("new", "x", "y").copy(addedAtSec = 9)),
        )
        assertEquals(listOf("new", "old"), library.newestSongs.map { it.title })
    }

    @Test
    fun `sameSongAs finds the library's copy of a song held under another id`() {
        val onPhone = song("northern lights", "vela", "almost home")
        val library = MusicLibrary.from(listOf(onPhone))
        // The Plex copy of the same song: different id, same names (any case).
        val fromPlex = onPhone.copy(id = "plex:42", title = "Northern Lights", artist = "Vela", album = "Almost Home")
        assertEquals(onPhone, library.sameSongAs(fromPlex))
    }

    @Test
    fun `sameSongAs finds nothing for a song the library doesn't hold`() {
        // Offline mode: a Plex song that isn't downloaded isn't in the library, so a playlist skips it.
        val library = MusicLibrary.from(listOf(song("a", "harbor", "road")))
        assertEquals(null, library.sameSongAs(song("b", "harbor", "road").copy(id = "plex:7")))
    }
}
