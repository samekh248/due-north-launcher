package app.duenorth.launcher.data.background

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Your own picture behind the glass (settings › look › background image).
 *
 *   photo picker ──uri──▶ import() ──▶ shrink to ~screen size ──▶ files/background.jpg
 *                                                                   │
 *   shell ◀── ImageBitmap ◀── load() ◀─────────────────────────────┘
 *
 * Why copy instead of remembering the photo's Uri? A picker Uri can stop
 * working (photo deleted, moved to the cloud, permission expires). A private,
 * screen-sized copy always loads, offline, in a few milliseconds, and uses
 * far less memory than a 50-megapixel original.
 *
 * The system photo picker needs no storage permission: it only hands us the
 * one photo the user tapped.
 */
class BackgroundImageRepository(private val context: Context) {

    private val file = File(context.filesDir, "background.jpg")

    /**
     * Copies the picked photo in, scaled so it covers the screen with a
     * margin for tilt parallax. Returns a new version number to store in
     * settings (so every screen reloads it), or null if it couldn't be read.
     */
    suspend fun import(uri: Uri): Long? = withContext(Dispatchers.IO) {
        try {
            val metrics = context.resources.displayMetrics
            // 20% bigger than the screen, so tilting never reveals an edge.
            val targetW = metrics.widthPixels * OVERSCAN
            val targetH = metrics.heightPixels * OVERSCAN
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val scale = max(targetW / info.size.width, targetH / info.size.height)
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // so we can compress it
            }
            // Write to a temp file, then swap it in, so a crash mid-write never leaves half an image.
            val temp = File(context.filesDir, "background.tmp")
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            bitmap.recycle()
            if (!temp.renameTo(file)) {
                temp.delete()
                return@withContext null
            }
            System.currentTimeMillis()
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't import background", e)
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "No access to that photo", e)
            null
        }
    }

    /** The saved image, or null if there isn't one. */
    suspend fun load(): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        BitmapFactory.decodeFile(file.path)?.asImageBitmap()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
        Unit
    }

    private companion object {
        const val TAG = "BackgroundImage"
        const val OVERSCAN = 1.2f
        const val JPEG_QUALITY = 90
    }
}

/**
 * The background image for [version] (0 = none). Reloads only when the
 * version changes, i.e. when the user picks a new photo or removes it.
 */
@Composable
fun rememberBackgroundImage(repository: BackgroundImageRepository, version: Long): ImageBitmap? {
    val image by produceState<ImageBitmap?>(initialValue = null, version) {
        value = if (version == 0L) null else repository.load()
    }
    return image
}
