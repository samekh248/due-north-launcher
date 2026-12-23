package app.duenorth.launcher.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * An app's icon, ready to draw: full colour, already cut to a squircle.
 * [monochrome] icons are the app's own one-colour glyph (the "themed icon"
 * Android shows on Pixel); draw them tinted with the text colour.
 */
@Immutable
data class AppIcon(val image: ImageBitmap, val monochrome: Boolean = false)

/**
 * Loads app icons for the all apps list, in their normal colours, each cut to
 * the same squircle (a rounded square, softer than a rounded rectangle):
 *
 *   adaptive icon (almost every app today)
 *     → its background + foreground layers, clipped to the squircle
 *   old-style icon (one flat picture)
 *     → drawn smaller on a white squircle, so every icon has the same outline
 *
 *   ╭────────╮     A squircle is |x|⁴ + |y|⁴ = 1: flat sides like a square,
 *   │        │     corners that curve smoothly into them. Android's own icon
 *   │        │     mask follows the phone's theme (a circle on Pixel), so we
 *   ╰────────╯     cut our own instead of using it.
 *
 * Icons come from [LauncherApps] (no permission needed) and are kept in a
 * memory cache, so scrolling back never reloads them. When an app is updated
 * (it may ship a new icon), [forget] drops its pictures and bumps [version],
 * so the icons on screen load again.
 */
class AppIconLoader(context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val density = context.resources.displayMetrics.densityDpi

    private val cache = LruCache<String, AppIcon>(400)
    private val missing = LruCache<String, Boolean>(200)

    /** At most 4 decodes at once, so a fast fling can't flood the main thread's frames. */
    private val decodes = Semaphore(4)

    /**
     * Goes up by one each time [forget] drops an app's icons. Icon views read it
     * in their key(), so a changed icon is reloaded straight away instead of
     * the old picture lingering until you scroll it away. Compose state (not a
     * Flow) so reading it costs nothing; only written on the main thread.
     */
    var version by mutableIntStateOf(0)
        private set

    fun cached(app: LaunchableApp, sizePx: Int): AppIcon? = cache.get(key(app, sizePx))

    /**
     * An app was installed, updated or changed: drop its icons (every size,
     * colour and one-colour), so the next look-up reads the new ones.
     *
     *   cache keys look like  "com.example/.Main#0@96"  and  "…@96/mono"
     *                          └── package ──┘
     */
    fun forget(packageName: String) {
        val prefix = "$packageName/"
        val gone = cache.snapshot().keys.filter { it.startsWith(prefix) } +
            missing.snapshot().keys.filter { it.startsWith(prefix) }
        if (gone.isEmpty()) return
        gone.forEach { cache.remove(it); missing.remove(it) }
        version++
    }

    suspend fun load(app: LaunchableApp, sizePx: Int): AppIcon? {
        val k = key(app, sizePx)
        cache.get(k)?.let { return it }
        if (missing.get(k) == true) return null
        return withContext(Dispatchers.IO) { decodes.withPermit { loadNow(app, sizePx) } }
            .also { icon -> if (icon != null) cache.put(k, icon) else missing.put(k, true) }
    }

    /**
     * The app's one-colour glyph, for places where icons stay neutral (the
     * quick access bubbles). Most apps ship one for Android's themed icons. Falls
     * back to the normal full-colour icon when an app doesn't.
     */
    suspend fun loadMonochrome(app: LaunchableApp, sizePx: Int): AppIcon? {
        val k = key(app, sizePx) + "/mono"
        cache.get(k)?.let { return it }
        // No glyph: the colour icon stands in, and is remembered under this key
        // too. Otherwise [cachedMonochrome] would never find it, and the bubble
        // would pop in (after another look-up) every time quick access opened.
        val icon = withContext(Dispatchers.IO) { decodes.withPermit { loadMonochromeNow(app, sizePx) } }
            ?: load(app, sizePx)
        if (icon != null) cache.put(k, icon)
        return icon
    }

    fun cachedMonochrome(app: LaunchableApp, sizePx: Int): AppIcon? = cache.get(key(app, sizePx) + "/mono")

    private fun loadMonochromeNow(app: LaunchableApp, sizePx: Int): AppIcon? = runCatching {
        val info = launcherApps.resolveActivity(Intent().setComponent(app.componentName), app.user)
            ?: return null
        val glyph = (info.getIcon(density) as? AdaptiveIconDrawable)?.monochrome ?: return null
        val bitmap = createBitmap(sizePx, sizePx)
        // Same 108 → 72 unit trim as the colour icons (see squircleBitmap).
        val bleed = sizePx / 4
        glyph.setBounds(-bleed, -bleed, sizePx + bleed, sizePx + bleed)
        glyph.draw(Canvas(bitmap))
        AppIcon(bitmap.asImageBitmap(), monochrome = true)
    }.getOrNull()

    private fun loadNow(app: LaunchableApp, sizePx: Int): AppIcon? = runCatching {
        val info = launcherApps.resolveActivity(Intent().setComponent(app.componentName), app.user)
            ?: return null
        AppIcon(squircleBitmap(info.getIcon(density), sizePx).asImageBitmap())
    }.getOrNull()

    private fun key(app: LaunchableApp, sizePx: Int) = "${app.key}@$sizePx"
}

/** Draws [icon] into a [size]×[size] bitmap, clipped to a squircle. */
private fun squircleBitmap(icon: Drawable, size: Int): Bitmap {
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    canvas.clipPath(squirclePath(size.toFloat()))
    if (icon is AdaptiveIconDrawable) {
        // Adaptive layers are 108 units wide but only the middle 72 are meant to
        // show: so each layer is drawn 1.5× the icon size, centred, and the clip trims the rest.
        val bleed = size / 4
        listOfNotNull(icon.background, icon.foreground).forEach { layer ->
            layer.setBounds(-bleed, -bleed, size + bleed, size + bleed)
            layer.draw(canvas)
        }
    } else {
        canvas.drawColor(Color.WHITE)
        val inset = (size * LEGACY_INSET).toInt()
        icon.setBounds(inset, inset, size - inset, size - inset)
        icon.draw(canvas)
    }
    return bitmap
}

/**
 * The squircle outline, traced as points around the curve |x|ⁿ + |y|ⁿ = 1
 * (n = [SQUIRCLE_EXPONENT]) and scaled to [size]. 2 would be a circle; higher is squarer.
 */
private fun squirclePath(size: Float): Path {
    val r = size / 2
    val path = Path()
    for (i in 0..SQUIRCLE_POINTS) {
        val t = 2 * PI * i / SQUIRCLE_POINTS
        val c = cos(t)
        val s = sin(t)
        // Signed power keeps each point in its own quadrant.
        val x = r + r * sign(c) * abs(c).pow(2.0 / SQUIRCLE_EXPONENT)
        val y = r + r * sign(s) * abs(s).pow(2.0 / SQUIRCLE_EXPONENT)
        if (i == 0) path.moveTo(x.toFloat(), y.toFloat()) else path.lineTo(x.toFloat(), y.toFloat())
    }
    path.close()
    return path
}

private const val SQUIRCLE_EXPONENT = 4.0
private const val SQUIRCLE_POINTS = 96

/** How far an old-style icon sits in from the squircle's edge, as a share of the size. */
private const val LEGACY_INSET = 0.14f
