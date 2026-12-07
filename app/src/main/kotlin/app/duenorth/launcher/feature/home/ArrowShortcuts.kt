package app.duenorth.launcher.feature.home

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
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
import app.duenorth.launcher.core.util.clipRevealOptions
import app.duenorth.launcher.core.util.toAndroidRect
import app.duenorth.launcher.data.apps.AppIcon
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.appmenu.AppContextMenu

/*
 * What's in quick access: apps, kept by QuickAccessRepository (your picks
 * from settings, or your default apps until you pick).
 *
 *   QuickAccessRepository.shortcuts ──▶ ArrowMenu (labels, icons, open, options)
 *                                            │
 *                                            ▼
 *                              DueNorthShell draws it round the arrow
 */

/**
 * The arrow menu for home, or null when it's switched off (or there's
 * nothing to show). [enabled] is false on every screen but home.
 */
@Composable
fun rememberArrowShortcuts(settings: LauncherSettings, enabled: Boolean): ArrowMenu? {
    val container = appContainer()
    val context = LocalContext.current
    val view = LocalView.current
    val apps by container.quickAccess.shortcuts.collectAsStateWithLifecycle()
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
            // Rest on a bubble: the same app menu as everywhere, plus "move earlier".
            options = { index, onDismiss ->
                val app = apps[index]
                AppContextMenu(
                    app = app,
                    onDismiss = onDismiss,
                    extra = if (index > 0) {
                        listOf(ContextMenuItem("move earlier") { container.quickAccess.moveEarlier(app) })
                    } else {
                        emptyList()
                    },
                )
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
