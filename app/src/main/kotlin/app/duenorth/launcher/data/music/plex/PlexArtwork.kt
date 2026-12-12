package app.duenorth.launcher.data.music.plex

import android.content.Context
import app.duenorth.launcher.data.music.online.OnlineHttp
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Album covers from your Plex server, saved on the phone the first time
 * they're shown, so the library looks the same offline.
 */
class PlexArtwork(context: Context, private val plex: PlexAccount) {
    private val dir = File(context.filesDir, "music/plex-art")

    fun cached(key: String): File? = file(key).takeIf { it.isFile && it.length() > 0 }

    /**
     * At most a few covers come from the server at once. A playlist is often
     * the same album many rows in a row: the rows queue here, and all but the
     * first find the saved file when their turn comes instead of fetching it again.
     */
    private val fetches = Semaphore(MAX_AT_ONCE)

    suspend fun fetch(key: String): File? {
        cached(key)?.let { return it }
        return fetches.withPermit { cached(key) ?: download(key) }
    }

    private suspend fun download(key: String): File? {
        val url = plex.artworkUrl(key, SIZE_PX) ?: return null
        val response = try {
            OnlineHttp.get(url, mapOf("Accept" to "image/*"))
        } catch (_: IOException) {
            return null
        }
        if (!response.ok || response.body.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            dir.mkdirs()
            val target = file(key)
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeBytes(response.body)
            tmp.renameTo(target)
            target
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) { dir.deleteRecursively() }

    private fun file(key: String) = File(dir, OnlineHttp.cacheName(key) + ".jpg")

    private companion object {
        /** One size for everything: sharp at now playing's full width, small on disk. */
        const val SIZE_PX = 640
        const val MAX_AT_ONCE = 4
    }
}
