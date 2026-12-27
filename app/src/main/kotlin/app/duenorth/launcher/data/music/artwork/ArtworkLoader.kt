package app.duenorth.launcher.data.music.artwork

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import app.duenorth.launcher.data.music.online.OnlineArtwork
import app.duenorth.launcher.data.music.plex.PlexAccount
import app.duenorth.launcher.data.music.plex.PlexArtwork
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
 *
 * When a file has no cover and settings › music › find missing album art
 * is on, [online] looks one up by album and artist name and saves it:
 *
 *   memory cache ─▶ the file's own cover ─▶ saved online cover ─▶ look it up online
 */
class ArtworkLoader(
    private val context: Context,
    private val online: OnlineArtwork,
    /** Covers from your Plex server (keys "plexart:…"). */
    private val plexArt: PlexArtwork,
    /** settings › music › find missing album art. */
    private val onlineEnabled: () -> Boolean,
) {
    /**
     * Which album a key belongs to (artist, title), for online look-ups.
     * Filled in by LibraryRepository whenever the library is (re)read.
     */
    @Volatile
    var albumNames: Map<String, AlbumNames> = emptyMap()

    /** Sized in kilobytes: ~48 MB of decoded pictures (a full-width cover is up to 7). */
    private val cache = object : LruCache<String, Bitmap>(48 * 1024) {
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
        val local = withContext(Dispatchers.IO) {
            decodes.withPermit { loadNow(key, sizePx) ?: loadSavedOnline(key, sizePx) }
        }
        if (local != null) return local.also { cache.put(k, it) }

        // A Plex cover: fetch it from the server (and keep it for offline).
        if (key.startsWith(PlexAccount.ART_PREFIX)) {
            plexArt.fetch(key)?.let { file -> withContext(Dispatchers.IO) { decodeFile(file, sizePx) } }?.let { return it.also { cache.put(k, it) } }
        }

        // Nothing on the phone. Look it up online (outside the decode permit:
        // a slow network must never hold up covers that are on the phone).
        val names = albumNames[key]
        if (names == null || !onlineEnabled() || online.knownMissing(names.artist, names.album)) {
            // Not "missing" (so it's tried again next time) when:
            //   a Plex cover didn't arrive     the server wasn't reached yet
            //   we don't know the album yet    the library hasn't been read since the app
            //                                  started (a restored queue, played from home),
            //                                  so a cover saved online earlier couldn't be found
            if (!key.startsWith(PlexAccount.ART_PREFIX) && names != null) missing.put(k, true)
            return null
        }
        val file = online.fetch(names.artist, names.album) ?: return null // offline: no "missing" mark, retry later
        return withContext(Dispatchers.IO) { decodeFile(file, sizePx) }?.also { cache.put(k, it) }
    }

    /**
     * [load], but a Plex cover that didn't arrive (server busy or slow to
     * answer) gets a couple more tries while the caller is still waiting,
     * i.e. while its row is on screen. Without this the row kept its
     * placeholder until you scrolled away and back.
     */
    suspend fun loadPatiently(key: String, sizePx: Int): Bitmap? {
        load(key, sizePx)?.let { return it }
        if (!key.startsWith(PlexAccount.ART_PREFIX)) return null
        for (wait in PLEX_RETRY_MS) {
            delay(wait)
            load(key, sizePx)?.let { return it }
        }
        return null
    }

    /** Forget "no picture" answers, e.g. after online look-ups are switched on. */
    fun forgetMissing() = missing.evictAll()

    /** Drops every picture from memory, e.g. after saved covers were deleted. */
    fun clearMemory() {
        cache.evictAll()
        missing.evictAll()
    }

    /** Blocking version for the player service's background thread. */
    fun loadBlocking(key: String, sizePx: Int): Bitmap? =
        cache.get(cacheKey(key, sizePx))
            ?: (loadNow(key, sizePx) ?: loadSavedOnline(key, sizePx) ?: loadPlexBlocking(key, sizePx))
                ?.also { cache.put(cacheKey(key, sizePx), it) }

    /** The service's thread may wait for a Plex cover (the lock screen shows it once it arrives). */
    private fun loadPlexBlocking(key: String, sizePx: Int): Bitmap? {
        if (!key.startsWith(PlexAccount.ART_PREFIX)) return null
        val file = runBlocking { plexArt.fetch(key) } ?: return null
        return decodeFile(file, sizePx)
    }

    /** A cover fetched online earlier, from disk. Never touches the network. */
    private fun loadSavedOnline(key: String, sizePx: Int): Bitmap? {
        if (key.startsWith(PlexAccount.ART_PREFIX)) plexArt.cached(key)?.let { return decodeFile(it, sizePx) }
        val names = albumNames[key] ?: return null
        val file = online.cached(names.artist, names.album) ?: return null
        return decodeFile(file, sizePx)
    }

    /** Decodes a jpeg at roughly [sizePx]: inSampleSize skips pixels while reading, saving memory. */
    private fun decodeFile(file: File, sizePx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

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

    /** The names an online look-up searches for. */
    data class AlbumNames(val artist: String, val album: String)

    /** Small and large requests are cached separately: a 52dp thumb shouldn't be stretched to 360dp. */
    private fun cacheKey(key: String, sizePx: Int) = "$key@${if (sizePx > SMALL_PX) "l" else "s"}"

    companion object {
        private const val ALBUM = "album:"
        private const val SMALL_PX = 256

        /** Waits between tries for a Plex cover (see [loadPatiently]). */
        private val PLEX_RETRY_MS = listOf(3_000L, 10_000L)

        fun albumKey(albumId: Long) = "$ALBUM$albumId"

        /**
         * Artwork travels to the player service inside the song's metadata as
         * a URI. This made-up scheme marks it as one of our keys, which the
         * service's bitmap loader (ArtworkBitmapLoader) understands.
         *
         * Other apps can't open it, so once a song is queued the service swaps
         * it for an [ArtworkProvider] content:// address (see
         * LibraryCallback.playableItems). [fromUri] reads both kinds back.
         */
        const val URI_SCHEME = "duenorth-art"
        fun toUri(key: String): Uri = Uri.Builder().scheme(URI_SCHEME).opaquePart(key).build()
        fun fromUri(uri: Uri): String? =
            if (uri.scheme == URI_SCHEME) uri.schemeSpecificPart else ArtworkProvider.keyFrom(uri)
    }
}
