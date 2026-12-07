package app.duenorth.launcher.feature.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.ArrowMenuTokens
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.ArrowMenu
import app.duenorth.launcher.core.designsystem.components.ArrowMenuItem
import app.duenorth.launcher.core.util.clipRevealOptions
import app.duenorth.launcher.core.util.toAndroidRect
import app.duenorth.launcher.data.apps.AppIcon
import app.duenorth.launcher.data.apps.DefaultAppResolver
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.SavedList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * What the arrow shortcuts are: apps, from settings › home › arrow shortcuts.
 *
 *   settings.arrowShortcuts ──┐
 *   installed apps ───────────┼──▶ resolve ──▶ ArrowMenu (labels, icons, open)
 *   your default apps ────────┘                    │
 *                                                  ▼
 *                                   DueNorthShell draws it round the arrow
 *
 * Until you pick your own, it offers your default camera, maps, calendar,
 * browser and music apps, so holding the arrow does something useful from
 * the first day.
 */
object ArrowShortcuts {

    /** Your picks in order (uninstalled ones drop out), or the defaults if you haven't picked any. */
    fun resolve(saved: List<String>, installed: List<LaunchableApp>, defaultPackages: List<String>): List<LaunchableApp> {
        val unique = installed.distinctBy { it.settingsKey } // personal profile first, see AppsRepository
        val apps = if (saved.isNotEmpty()) {
            SavedList.resolve(saved, unique) { it.settingsKey }
        } else {
            defaultPackages.mapNotNull { pkg -> unique.firstOrNull { it.componentName.packageName == pkg } }.distinct()
        }
        return apps.take(ArrowMenuTokens.MAX_SHORTCUTS)
    }

    /**
     * Packages of your default camera, maps, calendar, browser and music apps,
     * in that order. Asks the package manager, so call it off the main thread.
     */
    fun defaultPackages(context: Context): List<String> {
        val defaults = DefaultAppResolver(context)
        val camera = context.packageManager
            .resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        return listOfNotNull(
            camera,
            defaults.packageFor(DefaultAppResolver.Job.Maps),
            defaults.packageFor(DefaultAppResolver.Job.Calendar),
            defaults.packageFor(DefaultAppResolver.Job.Browser),
            defaults.packageFor(DefaultAppResolver.Job.Music),
        ).distinct()
    }
}

/**
 * The arrow menu for home, or null when it's switched off (or there's
 * nothing to show). [enabled] is false on every screen but home.
 */
@Composable
fun rememberArrowShortcuts(settings: LauncherSettings, enabled: Boolean): ArrowMenu? {
    val container = appContainer()
    val context = LocalContext.current
    val view = LocalView.current
    val installed by container.appsRepository.apps.collectAsStateWithLifecycle()

    // Re-asked whenever apps change (you might have just picked a new default browser).
    val defaults by produceState(emptyList<String>(), installed) {
        value = withContext(Dispatchers.Default) { ArrowShortcuts.defaultPackages(context) }
    }
    val apps = remember(settings.arrowShortcuts, installed, defaults) {
        ArrowShortcuts.resolve(settings.arrowShortcuts, installed.orEmpty(), defaults)
    }
    if (!enabled || !settings.arrowShortcutsOn || apps.isEmpty()) return null

    return remember(apps) {
        ArrowMenu(
            items = apps.map { app -> ArrowMenuItem(app.key, app.label.lowercase()) { ShortcutIcon(app) } },
            onOpen = { index, bounds ->
                val app = apps[index]
                val rect = bounds?.toAndroidRect()
                val opened = container.appsRepository.launch(app, rect, rect?.let { clipRevealOptions(view, it) })
                if (!opened) Toast.makeText(context, "${app.label.lowercase()} isn't installed any more", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

/**
 * The app's icon inside its bubble: its one-colour glyph in the text colour
 * when it has one (icons stay neutral, like the line icons on home), else
 * its normal icon.
 */
@Composable
private fun ShortcutIcon(app: LaunchableApp) {
    val loader = appContainer().appIcons
    val sizePx = with(LocalDensity.current) { ArrowMenuTokens.Icon.roundToPx() }
    val icon by produceState<AppIcon?>(loader.cachedMonochrome(app, sizePx), app.key, sizePx) {
        if (value == null) value = loader.loadMonochrome(app, sizePx)
    }
    icon?.let {
        Image(
            bitmap = it.image,
            contentDescription = null, // the arrow's actions already name each shortcut
            colorFilter = if (it.monochrome) ColorFilter.tint(DueNorthTheme.colors.text) else null,
            modifier = Modifier.size(ArrowMenuTokens.Icon),
        )
    }
}
