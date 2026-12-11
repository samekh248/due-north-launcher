package app.duenorth.launcher.feature.home

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.util.clipRevealOptions
import app.duenorth.launcher.core.util.toAndroidRect
import app.duenorth.launcher.data.apps.AppIcon
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.appmenu.AppContextMenu
import app.duenorth.launcher.data.music.library.MusicShortcut
import app.duenorth.launcher.feature.music.rememberMusicArrowShortcuts

/*
 * What's in quick access: your apps, kept by QuickAccessRepository (your
 * picks from settings, or your default apps until you pick), then settings,
 * which is always the last bubble.
 *
 *   QuickAccessRepository.shortcuts ─┐
 *                                    ├─▶ ArrowMenu (labels, icons, open, options)
 *   settings (fixed, no options) ────┘           │
 *                                                ▼
 *                              DueNorthShell draws it round the arrow
 */

/** The settings bubble's key. It can't clash with an app's (those are component names). */
private const val SETTINGS_KEY = "due-north/settings"

/**
 * The arrow menu for home, or null when it's switched off. [enabled] is
 * false on every screen but home (or the music hub, in music only mode).
 * [onOpenSettings] runs for the settings bubble. In music only mode the
 * bubbles are your music instead of apps (feature/music/MusicShortcuts.kt),
 * and [onOpenMusic] opens an album, artist or playlist.
 */
@Composable
fun rememberArrowShortcuts(
    settings: LauncherSettings,
    enabled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenMusic: (MusicShortcut) -> Unit = {},
): ArrowMenu? {
    if (settings.musicOnly) {
        // Always composed in music only mode (an if on a setting, not on the screen),
        // so the bubbles' list stays warm while you move around.
        val music = rememberMusicArrowShortcuts(onOpenSettings, onOpenMusic)
        return music.takeIf { enabled && settings.arrowShortcutsOn }
    }
    val container = appContainer()
    val context = LocalContext.current
    val view = LocalView.current
    val apps by container.quickAccess.shortcuts.collectAsStateWithLifecycle()
    // rememberUpdatedState: the menu below is remembered, but should always call the latest lambda.
    val openSettings by rememberUpdatedState(onOpenSettings)
    // Load the bubbles' icons ahead of time, so they're ready the moment you
    // hold the arrow instead of popping in while the bubbles spring out.
    val iconPx = with(LocalDensity.current) { ArrowMenuTokens.Icon.roundToPx() }
    LaunchedEffect(apps, iconPx) { apps.forEach { container.appIcons.loadMonochrome(it, iconPx) } }
    if (!enabled || !settings.arrowShortcutsOn) return null

    return remember(apps) {
        val settingsBubble = ArrowMenuItem(SETTINGS_KEY, "settings", hasOptions = false) {
            LineIcon(DueNorthIcons.Settings, contentDescription = null, size = ArrowMenuTokens.LineIcon, tint = DueNorthTheme.colors.homeIcon)
        }
        ArrowMenu(
            items = apps.map { app -> ArrowMenuItem(app.key, app.label.lowercase()) { ShortcutIcon(app) } } + settingsBubble,
            onOpen = { index, bounds ->
                val app = apps.getOrNull(index)
                if (app == null) {
                    openSettings() // past the apps is the settings bubble
                } else {
                    val rect = bounds?.toAndroidRect()
                    val opened = container.appsRepository.launch(app, rect, rect?.let { clipRevealOptions(view, it) })
                    if (!opened) Toast.makeText(context, "${app.label.lowercase()} isn't installed any more", Toast.LENGTH_SHORT).show()
                }
            },
            // Rest on an app's bubble: the same app menu as everywhere, plus "move earlier".
            // (Settings has none: its item says hasOptions = false, so this never runs for it.)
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
 * The app's icon inside its bubble: its one-colour glyph, drawn in home's
 * icon colour (settings › look › icons; neutral by default, like the line
 * icons on home), when it has one. Otherwise its normal full-colour icon,
 * which can't be recoloured without looking wrong.
 */
@Composable
private fun ShortcutIcon(app: LaunchableApp) {
    val loader = appContainer().appIcons
    val sizePx = with(LocalDensity.current) { ArrowMenuTokens.Icon.roundToPx() }
    // key(): when this slot shows a different app, start over. Without it,
    // produceState would keep the old app's picture (its initial value is
    // only used the very first time).
    val icon by key(app.key, sizePx) {
        produceState<AppIcon?>(loader.cachedMonochrome(app, sizePx)) {
            if (value == null) value = loader.loadMonochrome(app, sizePx)
        }
    }
    icon?.let {
        Image(
            bitmap = it.image,
            contentDescription = null, // the arrow's actions already name each shortcut
            colorFilter = if (it.monochrome) ColorFilter.tint(DueNorthTheme.colors.homeIcon) else null,
            modifier = Modifier.size(ArrowMenuTokens.Icon),
        )
    }
}
