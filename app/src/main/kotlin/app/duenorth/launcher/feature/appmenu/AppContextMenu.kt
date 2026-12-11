package app.duenorth.launcher.feature.appmenu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.components.ContextMenu
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.apps.QuickAccessRepository
import app.duenorth.launcher.data.settings.SavedList

/*
 * The press-and-hold menu for an app. The same three choices wherever you
 * hold it (all apps, a pinned row on home, a quick access bubble), so you
 * only learn it once:
 *
 *   MAPS
 *   pin to home / unpin from home
 *   add to quick access / remove from quick access / quick access is full
 *   app info
 *
 * Each place can add its own words before ([leading]) or after ([extra]),
 * like "move earlier" on a quick access bubble. Every choice is optimistic:
 * the setting changes this frame and saves in the background.
 */
@Composable
fun AppContextMenu(
    app: LaunchableApp,
    onDismiss: () -> Unit,
    leading: List<ContextMenuItem> = emptyList(),
    extra: List<ContextMenuItem> = emptyList(),
) {
    val container = appContainer()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val quick by container.quickAccess.shortcuts.collectAsStateWithLifecycle()
    val key = app.settingsKey
    val pinned = key in settings?.pinnedApps.orEmpty()
    val inQuickAccess = quick.any { it.settingsKey == key }

    val items = leading + listOf(
        ContextMenuItem(if (pinned) "unpin from home" else "pin to home") {
            // Pins belong to the mode you're in.
            container.settingsRepository.update { s -> s.editMode { it.copy(pinnedApps = SavedList.toggle(it.pinnedApps, key)) } }
        },
        when {
            inQuickAccess -> ContextMenuItem("remove from quick access") { container.quickAccess.remove(app) }
            quick.size >= QuickAccessRepository.MAX -> ContextMenuItem("quick access is full", enabled = false) {}
            else -> ContextMenuItem("add to quick access") { container.quickAccess.add(app) }
        },
        ContextMenuItem("app info") { container.appsRepository.openAppInfo(app) },
    ) + extra

    ContextMenu(title = app.label.lowercase(), items = items, onDismiss = onDismiss)
}
