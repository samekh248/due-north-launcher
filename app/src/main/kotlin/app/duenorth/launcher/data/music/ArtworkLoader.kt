package app.duenorth.launcher.data.music

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Loads album art, fully offline, from the files themselves. No image
 * library needed: for a key "album:<id>", ContentResolver.loadThumbnail asks
 * Android for a ready-made, cached thumbnail of that album's cover.
 *
 * Results are kept in a memory cache (an LRU: least-recently-used pictures
 * are dropped first), so scrolling back up never reloads.
 *
 * Used by the UI (via rememberArtwork) and by the player service, which
 * shows the same picture on the lock screen and in the notification.
 */
class ArtworkLoader(private val context: Context) {

    /** Sized in kilobytes: ~32 MB of decoded pictures. */
    private val cache = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount / 1024
    }

    /** Remembers keys with no picture, so we don't retry them on every scroll. */
    private val missing = LruCache<String, Boolean>(512)

    /** At most 3 decodes at once: keeps fast flings from flooding the disk. */
    private val decodes = Semaphore(3)

    fun cached(key: String, sizePx: Int): Bitmap? = cache.get(cacheKey(key, sizePx))

    suspend fun load(key: String, sizePx: Int): Bitmap? {
        val k = cacheKey(key, sizePx)
        cache.get(k)?.let { return it }
        if (missing.get(k) == true) return null
        return withContext(Dispatchers.IO) {
            decodes.withPermit { loadNow(key, sizePx) }
        }.also { bitmap ->
            if (bitmap != null) cache.put(k, bitmap) else missing.put(k, true)
        }
    }

    /** Blocking version for the player service's background thread. */
    fun loadBlocking(key: String, sizePx: Int): Bitmap? =
        cache.get(cacheKey(key, sizePx)) ?: loadNow(key, sizePx)?.also { cache.put(cacheKey(key, sizePx), it) }

    private fun loadNow(key: String, sizePx: Int): Bitmap? = runCatching {
        when {
            key.startsWith(ALBUM) -> {
                val albumId = key.removePrefix(ALBUM).toLong()
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId)
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            }
            else -> null
        }
    }.getOrNull()

    /** Small and large requests are cached separately: a 52dp thumb shouldn't be stretched to 360dp. */
    private fun cacheKey(key: String, sizePx: Int) = "$key@${if (sizePx > SMALL_PX) "l" else "s"}"

    companion object {
        private const val ALBUM = "album:"
        private const val SMALL_PX = 256

        fun albumKey(albumId: Long) = "$ALBUM$albumId"

        /**
         * Artwork travels to the player service inside the song's metadata as
         * a URI. This made-up scheme marks it as one of our keys, which the
         * service's bitmap loader (ArtworkBitmapLoader) understands.
         */
        const val URI_SCHEME = "duenorth-art"
        fun toUri(key: String): Uri = Uri.Builder().scheme(URI_SCHEME).opaquePart(key).build()
        fun fromUri(uri: Uri): String? = if (uri.scheme == URI_SCHEME) uri.schemeSpecificPart else null
    }
}
