package app.duenorth.launcher.data.music.online

import android.content.Context
import app.duenorth.launcher.data.music.Song
import app.duenorth.launcher.data.music.UNKNOWN_ARTIST
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** What the lyrics view can show for a song. */
sealed interface LyricsResult {
    data class Found(val lyrics: Lyrics) : LyricsResult
    data object Instrumental : LyricsResult
    data object NotFound : LyricsResult
    /** Couldn't reach the lyrics site and nothing is saved yet. */
    data object Offline : LyricsResult
    /** Look-ups are switched off in settings › music and nothing is saved. */
    data object SwitchedOff : LyricsResult
}

/**
 * Synced lyrics from LRCLIB (lrclib.net), a free, open lyrics database.
 * Each answer is saved under files/music/lyrics/, so a song's lyrics work
 * offline after the first time; "not found" is saved too, and retried after
 * [RETRY_DAYS].
 *
 * Sent: the song title, artist, album and length. Nothing else.
 */
class LyricsRepository(context: Context, private val enabled: () -> Boolean) {
    private val dir = File(context.filesDir, "music/lyrics")
    private val json = Json { ignoreUnknownKeys = true }

    /** What we keep on disk: LRCLIB's answer, trimmed to what we use. */
    @Serializable
    private data class Saved(val synced: String? = null, val plain: String? = null, val instrumental: Boolean = false)

    suspend fun lyrics(song: Song): LyricsResult {
        val file = File(dir, OnlineHttp.cacheName(song.artist, song.title, song.album) + ".json")
        readSaved(file)?.let { (saved, age) ->
            val nothing = saved.synced == null && saved.plain == null && !saved.instrumental
            if (!nothing || age < TimeUnit.DAYS.toMillis(RETRY_DAYS) || !enabled()) return saved.toResult()
        }
        if (!enabled()) return LyricsResult.SwitchedOff
        val saved = try {
            fetch(song)
        } catch (_: IOException) {
            return LyricsResult.Offline
        } catch (_: kotlinx.serialization.SerializationException) {
            return LyricsResult.NotFound
        }
        write(file, saved)
        return saved.toResult()
    }

    /** Exact match first (title + artist + album + length); then a looser search. */
    private suspend fun fetch(song: Song): Saved {
        val artist = song.artist.takeUnless { it == UNKNOWN_ARTIST }.orEmpty()
        val exact = buildString {
            append("https://lrclib.net/api/get?track_name=").append(OnlineHttp.encode(song.title))
            append("&artist_name=").append(OnlineHttp.encode(artist))
            append("&album_name=").append(OnlineHttp.encode(song.album))
            if (song.durationMs > 0) append("&duration=").append(song.durationMs / 1000)
        }
        val response = OnlineHttp.get(exact)
        if (response.ok) return parse(json.parseToJsonElement(response.text).jsonObject)
        if (response.code != 404) throw IOException("lrclib ${response.code}")

        val search = "https://lrclib.net/api/search?track_name=${OnlineHttp.encode(song.title)}&artist_name=${OnlineHttp.encode(artist)}"
        val results = OnlineHttp.get(search)
        if (!results.ok) throw IOException("lrclib ${results.code}")
        val hits = json.parseToJsonElement(results.text) as? JsonArray ?: return Saved()
        // Prefer a synced hit whose length is within 3 s of ours.
        val best = hits.map { it.jsonObject }
            .sortedByDescending { it.str("syncedLyrics") != null }
            .firstOrNull { hit ->
                val d = hit["duration"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                song.durationMs <= 0 || d == null || kotlin.math.abs(d * 1000 - song.durationMs) < 3_000
            }
        return best?.let(::parse) ?: Saved()
    }

    private fun parse(o: JsonObject) = Saved(
        synced = o.str("syncedLyrics"),
        plain = o.str("plainLyrics"),
        instrumental = o["instrumental"]?.jsonPrimitive?.booleanOrNull == true,
    )

    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun Saved.toResult(): LyricsResult = when {
        synced != null -> Lrc.parse(synced).takeIf { it.isNotEmpty() }?.let { LyricsResult.Found(Lyrics(it, synced = true)) }
            ?: plainResult()
        else -> plainResult()
    }

    private fun Saved.plainResult(): LyricsResult = when {
        plain != null -> LyricsResult.Found(Lyrics(Lrc.plain(plain), synced = false))
        instrumental -> LyricsResult.Instrumental
        else -> LyricsResult.NotFound
    }

    private suspend fun readSaved(file: File): Pair<Saved, Long>? = withContext(Dispatchers.IO) {
        if (!file.isFile) return@withContext null
        runCatching { json.decodeFromString(Saved.serializer(), file.readText()) to (System.currentTimeMillis() - file.lastModified()) }.getOrNull()
    }

    private suspend fun write(file: File, saved: Saved) = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, file.name + ".tmp")
            tmp.writeText(json.encodeToString(Saved.serializer(), saved))
            tmp.renameTo(file)
        }
    }

    /** Deletes every saved lyric (settings › music). */
    suspend fun clear() = withContext(Dispatchers.IO) { dir.deleteRecursively() }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { dir.walk().filter { it.isFile }.sumOf { it.length() } }

    private companion object {
        const val RETRY_DAYS = 14L
    }
}
