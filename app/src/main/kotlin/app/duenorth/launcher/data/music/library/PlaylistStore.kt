package app.duenorth.launcher.data.music.library

import android.content.Context
import androidx.compose.runtime.Immutable
import app.duenorth.launcher.data.storage.JsonFile
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/**
 * A playlist you made. It stores song ids only, so it stays tiny and a
 * song's tags are always read fresh from the library. Songs that have left
 * the phone are skipped when shown, but kept, so they come back if the file
 * does.
 */
@Immutable
@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val songIds: List<String> = emptyList(),
    val createdAtSec: Long = 0,
) {
    /** The songs still on the phone, in playlist order. */
    fun songs(library: MusicLibrary): List<Song> = songIds.mapNotNull(library::song)
}

/**
 * Your playlists, saved to one JSON file. Every change updates [playlists]
 * at once (the screen redraws this frame) and is written to disk just after.
 */
class PlaylistStore(context: Context, scope: CoroutineScope) {
    private val file = JsonFile(File(context.filesDir, "music/playlists.json"), ListSerializer(Playlist.serializer()))

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val saves = Channel<List<Playlist>>(Channel.CONFLATED)

    init {
        scope.launch {
            val saved = file.read().orEmpty()
            _playlists.update { early -> saved + early }
            saves.receiveAsFlow().collect { file.write(it) }
        }
    }

    fun playlist(id: String): Playlist? = _playlists.value.firstOrNull { it.id == id }

    /** Makes a playlist (optionally starting with [songs]) and returns its id. */
    fun create(name: String, songs: List<Song> = emptyList()): String {
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "new playlist" },
            songIds = songs.map { it.id },
            createdAtSec = System.currentTimeMillis() / 1000,
        )
        change { it + playlist }
        return playlist.id
    }

    fun rename(id: String, name: String) = edit(id) { it.copy(name = name.trim().ifEmpty { it.name }) }

    fun delete(id: String) = change { list -> list.filterNot { it.id == id } }

    /** Adds songs to the end, skipping ones already in the playlist. */
    fun add(id: String, songs: List<Song>) = edit(id) { p ->
        p.copy(songIds = p.songIds + songs.map { it.id }.filterNot { it in p.songIds }.distinct())
    }

    fun remove(id: String, songId: String) = edit(id) { p -> p.copy(songIds = p.songIds - songId) }

    private fun edit(id: String, transform: (Playlist) -> Playlist) =
        change { list -> list.map { if (it.id == id) transform(it) else it } }

    private fun change(transform: (List<Playlist>) -> List<Playlist>) {
        _playlists.update(transform)
        saves.trySend(_playlists.value)
    }
}
