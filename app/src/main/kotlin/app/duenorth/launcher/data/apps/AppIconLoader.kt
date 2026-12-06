package app.duenorth.launcher.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** An app's icon, ready to draw, and whether it's the one-colour version. */
@Immutable
data class AppIcon(val image: ImageBitmap, val monochrome: Boolean)

/**
 * Loads app icons for the all apps list, in Due North's neutral style:
 *
 *   app ships a monochrome icon (Android 13+ "themed icons")
 *     → that shape alone, which the list tints with the text colour
 *   app doesn't
 *     → its normal icon, which the list draws in greyscale
 *
 * Icons come from [LauncherApps] (no permission needed) and are kept in a
 * memory cache, so scrolling back never reloads them.
 */
class AppIconLoader(context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val density = context.resources.displayMetrics.densityDpi

    private val cache = LruCache<String, AppIcon>(400)
    private val missing = LruCache<String, Boolean>(200)

    /** At most 4 decodes at once, so a fast fling can't flood the main thread's frames. */
    private val decodes = Semaphore(4)

    fun cached(app: LaunchableApp, sizePx: Int): AppIcon? = cache.get(key(app, sizePx))

    suspend fun load(app: LaunchableApp, sizePx: Int): AppIcon? {
        val k = key(app, sizePx)
        cache.get(k)?.let { return it }
        if (missing.get(k) == true) return null
        return withContext(Dispatchers.IO) { decodes.withPermit { loadNow(app, sizePx) } }
            .also { icon -> if (icon != null) cache.put(k, icon) else missing.put(k, true) }
    }

    private fun loadNow(app: LaunchableApp, sizePx: Int): AppIcon? = runCatching {
        val info = launcherApps.resolveActivity(Intent().setComponent(app.componentName), app.user)
            ?: return null
        val icon = info.getIcon(density)
        val mono = (icon as? AdaptiveIconDrawable)?.monochrome
        if (mono != null) {
            // Wrapping the monochrome layer in an adaptive icon applies the
            // system's icon shape and safe-zone scaling for us.
            val shaped = AdaptiveIconDrawable(ColorDrawable(Color.TRANSPARENT), mono)
            AppIcon(shaped.toBitmap(sizePx, sizePx).asImageBitmap(), monochrome = true)
        } else {
            AppIcon(icon.toBitmap(sizePx, sizePx).asImageBitmap(), monochrome = false)
        }
    }.getOrNull()

    private fun key(app: LaunchableApp, sizePx: Int) = "${app.key}@$sizePx"
}
