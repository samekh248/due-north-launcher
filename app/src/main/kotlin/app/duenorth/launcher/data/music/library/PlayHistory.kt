package app.duenorth.launcher.data.music.library

import android.content.Context
import app.duenorth.launcher.data.storage.JsonFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** How often a song was played, and when last. */
@Serializable
data class PlayRecord(val count: Int, val lastPlayedSec: Long)

/**
 * What you've listened to, kept only on the phone. It powers "most played",
 * "recently played" and the recent pivot's "played lately".
 *
 *   MusicPlayer ── a song starts ──▶ record(id) ──▶ plays (StateFlow) ──▶ screens
 *                                         └──────▶ play-history.json
 *
 * Settings › music › clear play history wipes it.
 */
class PlayHistory(context: Context, private val scope: CoroutineScope) {
    private val file = JsonFile(
        File(context.filesDir, "music/play-history.json"),
        MapSerializer(String.serializer(), PlayRecord.serializer()),
    )

    private val _plays = MutableStateFlow<Map<String, PlayRecord>>(emptyMap())
    /** Song id → its record. Empty until the file has loaded (a few ms after start). */
    val plays: StateFlow<Map<String, PlayRecord>> = _plays.asStateFlow()

    /** CONFLATED: a burst of plays (skipping through songs) writes the file once. */
    private val saves = Channel<Map<String, PlayRecord>>(Channel.CONFLATED)

    init {
        scope.launch {
            val saved = file.read().orEmpty()
            // Plays recorded before the file finished loading are kept too.
            _plays.update { early -> saved + early.mapValues { (id, r) -> r.copy(count = r.count + (saved[id]?.count ?: 0)) } }
            saves.receiveAsFlow().collect { file.write(it) }
        }
    }

    fun record(songId: String, nowSec: Long = System.currentTimeMillis() / 1000) {
        _plays.update { plays ->
            val before = plays[songId]
            plays + (songId to PlayRecord(count = (before?.count ?: 0) + 1, lastPlayedSec = nowSec))
        }
        saves.trySend(_plays.value)
    }

    fun clear() {
        _plays.value = emptyMap()
        // Through the same line as every save (not a separate delete), so a save
        // that's still being written can't land afterwards and bring the old history back.
        saves.trySend(emptyMap())
    }

    companion object {
        /**
         * The playlists you use most: each one scores the plays of its songs, so a
         * playlist you play from often rises, wherever you started those songs from.
         * Ties: the one played from most recently first. Playlists you've never
         * played from are left out. [playlists] are (id, song ids) pairs.
         *
         *   road trip   12 + 4 + 9 plays  → 25   ┐
         *   focus        3 + 0 + 1 plays  →  4   ├─▶ road trip, focus
         *   new list     0 plays          →  –   ┘
         */
        fun playlistsUsedMost(playlists: List<Pair<String, List<String>>>, plays: Map<String, PlayRecord>, limit: Int = 4): List<String> =
            playlists
                .map { (id, songIds) ->
                    val records = songIds.mapNotNull(plays::get)
                    Triple(id, records.sumOf { it.count }, records.maxOfOrNull { it.lastPlayedSec } ?: 0L)
                }
                .filter { it.second > 0 }
                .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenByDescending { it.third })
                .map { it.first }
                .take(limit)

        /** Songs you've played most, most first (ties: the more recent first). */
        fun mostPlayed(plays: Map<String, PlayRecord>, library: MusicLibrary, limit: Int = AUTO_LIMIT): List<Song> =
            plays.entries
                .sortedWith(compareByDescending<Map.Entry<String, PlayRecord>> { it.value.count }.thenByDescending { it.value.lastPlayedSec })
                .mapNotNull { library.song(it.key) }
                .take(limit)

        /** Songs you've played, newest first. */
        fun recentlyPlayed(plays: Map<String, PlayRecord>, library: MusicLibrary, limit: Int = AUTO_LIMIT): List<Song> =
            plays.entries
                .sortedByDescending { it.value.lastPlayedSec }
                .mapNotNull { library.song(it.key) }
                .take(limit)

        /** Albums you've played from lately, newest first, each once. */
        fun albumsPlayedLately(plays: Map<String, PlayRecord>, library: MusicLibrary, limit: Int = 12): List<Album> =
            recentlyPlayed(plays, library, limit = AUTO_LIMIT)
                .mapNotNull { library.album(MusicLibrary.albumId(it.albumArtist, it.album)) }
                .distinctBy { it.id }
                .take(limit)

        const val AUTO_LIMIT = 50
    }
}
