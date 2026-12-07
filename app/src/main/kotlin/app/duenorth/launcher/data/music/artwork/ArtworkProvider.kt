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
 * Hands album covers to Android Auto.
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
 * a one-off read grant to (LibraryCallback grants the app that's browsing)
 * can open these addresses.
 */
class ArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read only")
        val context = context ?: throw FileNotFoundException()
        val key = uri.lastPathSegment ?: throw FileNotFoundException()
        val file = File(context.cacheDir, "auto-art/${OnlineHttp.cacheName(key)}.png")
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
        /** Auto draws browse thumbnails small; this stays sharp on a car screen. */
        private const val SIZE_PX = 320

        private fun authority(context: Context) = "${context.packageName}.artwork"

        /** The content:// address for an artwork key, or null when the song has no cover key. */
        fun uriFor(context: Context, artworkKey: String): Uri? =
            artworkKey.takeIf { it.isNotEmpty() }?.let {
                Uri.Builder().scheme("content").authority(authority(context)).appendPath("art").appendPath(it).build()
            }

        /** Lets [packageName] (e.g. Android Auto) read [uri] once we've handed it over. */
        fun grant(context: Context, packageName: String, uri: Uri) {
            context.grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
