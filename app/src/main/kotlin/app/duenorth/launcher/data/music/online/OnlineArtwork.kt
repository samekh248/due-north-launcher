package app.duenorth.launcher.data.music.online

import android.content.Context
import app.duenorth.launcher.data.music.library.UNKNOWN_ALBUM
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Finds a cover for an album whose files carry none, then keeps it on the
 * phone so it shows offline from then on.
 *
 *   "harbor & pine" + "the long road"
 *     │ 1. MusicBrainz: which release group is this? (an id)
 *     ▼
 *   coverartarchive.org/release-group/<id>/front-500  (a 500 px jpeg)
 *     │ 2. saved to files/music/online-art/<hash>.jpg
 *     ▼
 *   ArtworkLoader decodes it like any other picture
 *
 * Albums with no match get a small ".none" marker so we don't ask again for
 * [RETRY_DAYS]. A failed connection writes nothing: we simply try next time.
 */
class OnlineArtwork(context: Context) {
    private val dir = File(context.filesDir, "music/online-art")
    private val json = Json { ignoreUnknownKeys = true }

    /** Two screens asking for the same album at once share one look-up. */
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<File?>>()

    /** The saved cover, if we've fetched one before (works offline). */
    fun cached(artist: String, album: String): File? =
        file(artist, album).takeIf { it.isFile && it.length() > 0 }

    /** True when we already know there's nothing to find (recently). */
    fun knownMissing(artist: String, album: String): Boolean {
        val marker = marker(artist, album)
        return marker.exists() && System.currentTimeMillis() - marker.lastModified() < TimeUnit.DAYS.toMillis(RETRY_DAYS)
    }

    /** Looks the album up online. Null when there's no cover or no connection. */
    suspend fun fetch(artist: String, album: String): File? {
        if (album.isBlank() || album == UNKNOWN_ALBUM) return null
        cached(artist, album)?.let { return it }
        if (knownMissing(artist, album)) return null
        val key = OnlineHttp.cacheName(artist, album)
        val mine = CompletableDeferred<File?>()
        val existing = inFlight.putIfAbsent(key, mine)
        if (existing != null) return existing.await()
        return try {
            lookUp(artist, album).also { mine.complete(it) }
        } catch (e: Exception) {
            mine.complete(null)
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        } finally {
            inFlight.remove(key)
        }
    }

    private suspend fun lookUp(artist: String, album: String): File? {
        val groupId = try {
            MusicBrainzGate.run { findReleaseGroup(artist, album) }
        } catch (_: IOException) {
            return null // offline: try again another time
        }
        if (groupId == null) {
            markMissing(artist, album)
            return null
        }
        val image = try {
            OnlineHttp.get("https://coverartarchive.org/release-group/$groupId/front-500", mapOf("Accept" to "image/*"))
        } catch (_: IOException) {
            return null
        }
        if (!image.ok || image.body.isEmpty()) {
            if (image.code == 404) markMissing(artist, album)
            return null
        }
        return withContext(Dispatchers.IO) {
            dir.mkdirs()
            val target = file(artist, album)
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeBytes(image.body)
            tmp.renameTo(target)
            target
        }
    }

    /** MusicBrainz search; only a confident match (score ≥ 90 of 100) counts. */
    private suspend fun findReleaseGroup(artist: String, album: String): String? {
        val query = "releasegroup:\"${lucene(album)}\" AND artist:\"${lucene(artist)}\""
        val url = "https://musicbrainz.org/ws/2/release-group/?fmt=json&limit=3&query=${OnlineHttp.encode(query)}"
        val response = OnlineHttp.get(url)
        if (!response.ok) {
            if (response.code == 503) throw IOException("rate limited") // busy: not a "no"
            return null
        }
        val groups = json.parseToJsonElement(response.text).jsonObject["release-groups"]?.jsonArray ?: return null
        return groups
            .map { it.jsonObject }
            .firstOrNull { (it["score"]?.jsonPrimitive?.int ?: 0) >= MIN_SCORE }
            ?.get("id")?.jsonPrimitive?.content
    }

    private suspend fun markMissing(artist: String, album: String) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        marker(artist, album).apply { delete(); createNewFile() }
    }

    /** Deletes every saved cover (settings › music). */
    suspend fun clear() = withContext(Dispatchers.IO) { dir.deleteRecursively() }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { dir.walk().filter { it.isFile }.sumOf { it.length() } }

    private fun file(artist: String, album: String) = File(dir, OnlineHttp.cacheName(artist, album) + ".jpg")
    private fun marker(artist: String, album: String) = File(dir, OnlineHttp.cacheName(artist, album) + ".none")

    private companion object {
        const val MIN_SCORE = 90
        const val RETRY_DAYS = 14L

        /** Escapes Lucene's special characters so names like "AC/DC" search literally. */
        fun lucene(text: String) = text.replace(Regex("""([+\-&|!(){}\[\]^"~*?:\\/])"""), """\\$1""")
    }
}
