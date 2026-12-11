package app.duenorth.launcher.data.music.library

import app.duenorth.launcher.data.music.plex.PlexPlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Music only mode's quick access: saved keys and what they turn into, on plain data. */
class MusicQuickAccessTest {

    private fun song(id: String, album: String = "road", artist: String = "harbor") =
        Song(id = id, title = id, artist = artist, album = album, albumArtist = artist, durationMs = 1_000, artworkKey = "")

    private val library = MusicLibrary.from(
        listOf(song("a"), song("b"), song("c", album = "sea, salt & sky", artist = "crosby, stills")),
    )

    @Test
    fun `keys survive commas and odd characters, and read back the same`() {
        val album = library.albums.first { it.title.startsWith("sea") }
        val ref = MusicShortcutRef.album(album)
        assertFalse(',' in ref.key) // the saved list is comma-separated
        assertEquals(ref, MusicShortcutRef.parse(ref.key))
        assertEquals(MusicShortcutRef.artist("crosby, stills"), MusicShortcutRef.parse(MusicShortcutRef.artist("crosby, stills").key))
    }

    @Test
    fun `keys that aren't ours read back as nothing`() {
        assertNull(MusicShortcutRef.parse("com.spotify.music/.MainActivity"))
        assertNull(MusicShortcutRef.parse("album:"))
        assertNull(MusicShortcutRef.parse("none"))
    }

    @Test
    fun `your picks show in order, and ones that are gone drop out`() {
        val saved = listOf(
            MusicShortcutRef.playlist("p1").key,
            MusicShortcutRef.artist("harbor").key,
            MusicShortcutRef.song(song("gone")).key,
            MusicShortcutRef.playlist(MusicQuickAccess.RECENTLY_PLAYED_ID).key,
            MusicShortcutRef.playlist("plex-playlist:9").key,
        )
        val shown = MusicQuickAccess.resolve(
            saved, library, plays = emptyMap(),
            playlists = listOf(Playlist(id = "p1", name = "Road Trip")),
            plexPlaylists = listOf(PlexPlaylist(id = "plex-playlist:9", name = "Chill", songIds = emptyList())),
        )
        assertEquals(listOf("road trip", "harbor", "recently played", "chill"), shown.map { it.label })
    }

    @Test
    fun `until you pick, it offers albums you played lately, or the newest before you've played anything`() {
        val played = MusicQuickAccess.resolve(emptyList(), library, mapOf("c" to PlayRecord(1, 5)), emptyList(), emptyList())
        assertEquals(listOf("sea, salt & sky"), played.map { it.label })
        val fresh = MusicQuickAccess.resolve(emptyList(), library, emptyMap(), emptyList(), emptyList())
        assertEquals(library.recentlyAdded.size, fresh.size)
    }
}
