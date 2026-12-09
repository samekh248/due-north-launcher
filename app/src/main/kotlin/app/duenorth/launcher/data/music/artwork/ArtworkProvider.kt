package app.duenorth.launcher.data.music.artwork

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import app.duenorth.launcher.DueNorthApplication
import app.duenorth.launcher.data.music.online.OnlineHttp
import java.io.File
import java.io.FileNotFoundException

/**
 * Hands album covers to Android Auto: both its browse lists and its
 * now-playing card (the small player window on the car's home screen).
 *
 * Auto runs in its own app, so it can't call our ArtworkLoader. It reads
 * pictures through content:// addresses instead, and a ContentProvider is
 * how an app answers those:
 *
 *   Auto asks for content://app.duenorth.launcher.artwork/art/album%3A42
 *        │
 *        ▼
 *   ArtworkProvider ─▶ ArtworkLoader (file's own cover, Plex, saved online art)
 *        │             └─ written once as a small PNG in cache/auto-art/
 *        ▼
 *   the PNG, read-only
 *
 * Private by default (exported="false" in the manifest): only apps we hand
 * a read grant to can open these addresses. LibraryCallback grants the app
 * that's browsing, and the car apps for every song that gets queued.
 */
class ArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read only")
        val context = context ?: throw FileNotFoundException()
        val key = uri.lastPathSegment ?: throw FileNotFoundException()
        val file = File(context.cacheDir, "$CACHE_DIR/${OnlineHttp.cacheName(key)}.png")
        if (!file.isFile) {
            val artwork = (context.applicationContext as DueNorthApplication).container.artwork
            val bitmap = artwork.loadBlocking(key, SIZE_PX) ?: throw FileNotFoundException(key)
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tmp.renameTo(file)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "image/png"

    // Covers can only be read; the rest of ContentProvider's API isn't used.
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        /**
         * Big enough for Auto's full-screen now-playing art, still a quick
         * read for its small thumbnails. (The folder name carries the size, so
         * covers cached at an older size are simply left behind.)
         */
        private const val SIZE_PX = 512
        private const val CACHE_DIR = "auto-art-$SIZE_PX"

        /**
         * The apps that draw now playing in a car, which never browse us
         * first so never get a browse grant:
         *   Android Auto on the phone, and Android Automotive's media app.
         * Granting to an app that isn't installed just fails quietly.
         */
        val CAR_PACKAGES = listOf("com.google.android.projection.gearhead", "com.android.car.media")

        private const val ART_SEGMENT = "art"

        private fun authority(context: Context) = "${context.packageName}.artwork"

        /** The content:// address for an artwork key, or null when the song has no cover key. */
        fun uriFor(context: Context, artworkKey: String): Uri? =
            artworkKey.takeIf { it.isNotEmpty() }?.let {
                Uri.Builder().scheme("content").authority(authority(context)).appendPath(ART_SEGMENT).appendPath(it).build()
            }

        /**
         * The artwork key inside one of our content:// addresses, or null for
         * any other URI. Checks only the address's shape, so it needs no Context.
         */
        fun keyFrom(uri: Uri): String? {
            val segments = uri.pathSegments
            val ours = uri.scheme == "content" && uri.authority?.endsWith(".artwork") == true &&
                segments.size == 2 && segments[0] == ART_SEGMENT
            return if (ours) segments[1] else null
        }

        /** Lets [packageName] (e.g. Android Auto) read [uri] once we've handed it over. */
        fun grant(context: Context, packageName: String, uri: Uri) {
            context.grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        /** [grant] to every car app in [CAR_PACKAGES], skipping any that isn't installed. */
        fun grantToCars(context: Context, uri: Uri) {
            CAR_PACKAGES.forEach { runCatching { grant(context, it, uri) } }
        }
    }
}
