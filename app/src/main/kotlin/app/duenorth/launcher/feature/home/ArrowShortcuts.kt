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
import app.duenorth.launcher.data.apps.QuickAccessRepository
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.status.NotificationDigest
import app.duenorth.launcher.feature.appmenu.AppContextMenu
import app.duenorth.launcher.data.music.library.MusicShortcut
import app.duenorth.launcher.feature.music.rememberMusicArrowShortcuts
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/*
 * What's in quick access: your apps, kept by QuickAccessRepository (your
 * picks from settings, or your default apps until you pick), then a "+" in
 * each empty spot (tap: pick an app to add), then settings, which is always
 * the last bubble.
 *
 *   QuickAccessRepository.shortcuts ─┐
 *   each app's newest notification ──┤  (the line under its name while you hover)
 *   "+" × empty spots (open picker) ─┼─▶ ArrowMenu (labels, icons, open, options)
 *   settings (fixed, no options) ────┘           │
 *                                                ▼
 *                              DueNorthShell draws it round the arrow
 */

/** The settings bubble's key. It can't clash with an app's (those are component names). */
private const val SETTINGS_KEY = "due-north/settings"

/** Empty spots' keys: one per spot, so each bubble keeps its own animation. */
private const val ADD_KEY = "due-north/add/"

/**
 * The arrow menu for home, or null when it's switched off. [enabled] is
 * false on every screen but home (or the music hub, in a music mode).
 * [onOpenSettings] runs for the settings bubble, [onAddApp] for an empty
 * "+" spot (it opens the app picker). In a music mode the
 * bubbles are your music instead of apps (feature/music/MusicShortcuts.kt),
 * and [onOpenMusic] opens an album, artist or playlist.
 */
@Composable
fun rememberArrowShortcuts(
    settings: LauncherSettings,
    enabled: Boolean,
    onOpenSettings: () -> Unit,
    onAddApp: () -> Unit = {},
    onOpenMusic: (MusicShortcut) -> Unit = {},
): ArrowMenu? {
    if (settings.musicOnly) {
        // Always composed in a music mode (an if on a setting, not on the screen),
        // so the bubbles' list stays warm while you move around.
        val music = rememberMusicArrowShortcuts(onOpenSettings, onOpenMusic)
        return music.takeIf { enabled && settings.arrowShortcutsOn }
    }
    val container = appContainer()
    val context = LocalContext.current
    val view = LocalView.current
    val apps by container.quickAccess.shortcuts.collectAsStateWithLifecycle()
    // Each app's waiting notifications (package name → count + newest words), for the
    // line under its name while you hover it. Only watched while quick access can
    // open (home), so the notification listener can rest on other screens.
    val notifications by remember(enabled) {
        if (enabled) container.notificationStatus.facts.map(NotificationDigest::byApp) else flowOf(emptyMap())
    }.collectAsStateWithLifecycle(emptyMap())
    // rememberUpdatedState: the menu below is remembered, but should always call the latest lambda.
    val openSettings by rememberUpdatedState(onOpenSettings)
    val addApp by rememberUpdatedState(onAddApp)
    // Load the bubbles' icons ahead of time, so they're ready the moment you
    // hold the arrow instead of popping in while the bubbles spring out.
    val iconPx = with(LocalDensity.current) { ArrowMenuTokens.Icon.roundToPx() }
    LaunchedEffect(apps, iconPx) { apps.forEach { container.appIcons.loadMonochrome(it, iconPx) } }
    if (!enabled || !settings.arrowShortcutsOn) return null

    return remember(apps, notifications) {
        val settingsBubble = ArrowMenuItem(SETTINGS_KEY, "settings", hasOptions = false) {
            LineIcon(DueNorthIcons.Settings, contentDescription = null, size = ArrowMenuTokens.LineIcon, tint = DueNorthTheme.colors.homeIcon)
        }
        // Every spot you haven't filled shows a quiet "+": tap it to pick an app.
        val empty = (QuickAccessRepository.MAX - apps.size).coerceAtLeast(0)
        val addBubbles = List(empty) { i ->
            ArrowMenuItem(ADD_KEY + i, "add an app", hasOptions = false, actionLabel = "add an app") { AddIcon() }
        }
        ArrowMenu(
            items = apps.map { app ->
                // "2 new · ana: see you at 6", the same words as under a pinned app on home.
                val peek = HomeStatusText.pinnedApp(notifications[app.componentName.packageName])
                ArrowMenuItem(app.key, app.label.lowercase(), peek = peek) { ShortcutIcon(app) }
            } + addBubbles + settingsBubble,
            onOpen = { index, bounds ->
                val app = apps.getOrNull(index)
                when {
                    app == null && index < apps.size + empty -> addApp() // a "+" spot
                    app == null -> openSettings() // the last bubble is settings
                    else -> {
                        val rect = bounds?.toAndroidRect()
                        val opened = container.appsRepository.launch(app, rect, rect?.let { clipRevealOptions(view, it) })
                        if (!opened) Toast.makeText(context, "${app.label.lowercase()} isn't installed any more", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            // Hold an app's bubble once the menu rests (you let go off the bubbles): the same app menu as everywhere, plus "move earlier".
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
 * An empty spot: a thin "+" at secondary strength, so your real apps still
 * lead and the empty spots read as room to grow, not as more things to open.
 */
@Composable
private fun AddIcon() {
    LineIcon(
        DueNorthIcons.Plus,
        contentDescription = null,
        size = ArrowMenuTokens.LineIcon,
        tint = DueNorthTheme.colors.homeIcon.copy(alpha = ArrowMenuTokens.ADD_ICON_ALPHA),
    )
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
    // only used the very first time). loader.version: an app was updated.
    val icon by key(app.key, sizePx, loader.version) {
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
