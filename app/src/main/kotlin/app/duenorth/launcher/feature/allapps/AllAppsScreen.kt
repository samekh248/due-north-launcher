package app.duenorth.launcher.feature.allapps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.Entrance
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.components.SearchField
import app.duenorth.launcher.core.designsystem.components.SearchWithList
import app.duenorth.launcher.core.designsystem.components.SectionLabel
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.core.util.LaunchBounds
import app.duenorth.launcher.core.util.clipRevealOptions
import app.duenorth.launcher.core.util.toAndroidRect
import app.duenorth.launcher.core.util.trackLaunchBounds
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.feature.appmenu.AppContextMenu

/**
 * All apps, A–Z, with a filter field on top. Opened by the circled arrow, or
 * by the search button (then the field is focused and the keyboard shows).
 * Pressing "go" on the keyboard opens the first match. Press and hold an app
 * to pin it to home (or unpin it): its row then says "on home".
 *
 * [pickForQuickAccess]: opened from an empty "+" spot in quick access. Then a
 * tap adds the app to quick access instead of opening it, and [onPicked]
 * takes you back (optimistic: the setting is written in the background).
 */
@Composable
fun AllAppsScreen(
    focusSearch: Boolean,
    modifier: Modifier = Modifier,
    pickForQuickAccess: Boolean = false,
    onPicked: () -> Unit = {},
) {
    val container = appContainer()
    val viewModel: AllAppsViewModel = viewModel { AllAppsViewModel(container.appsRepository, container.settingsRepository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val quickAccess by container.quickAccess.shortcuts.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val entrance = rememberEntrance()
    // One place for "a row was chosen": open the app, or (picking) add it to quick access.
    val choose: (LaunchableApp, LaunchBounds?) -> Unit = { app, bounds ->
        if (pickForQuickAccess) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            if (!container.quickAccess.contains(app)) container.quickAccess.add(app)
            onPicked()
        } else if (bounds != null) {
            viewModel.launch(app, bounds.toAndroidRect(), clipRevealOptions(view, bounds))
        } else {
            viewModel.launch(app)
        }
    }

    SearchWithList(
        modifier = modifier.padding(horizontal = DueNorthLayout.ContentPadding),
        search = {
            SearchField(
                state = viewModel.query,
                placeholder = if (pickForQuickAccess) "pick an app for quick access" else "search apps",
                autoFocus = focusSearch,
                imeAction = ImeAction.Go,
                onAction = {
                    state.firstApp?.let { app ->
                        keyboard?.hide()
                        choose(app, null)
                    }
                },
                modifier = Modifier.entrance(entrance, 0),
            )
        },
    ) {
        when {
            state.loading -> Unit // the list is kept warm, so this is a blink at most
            state.sections.isEmpty() -> Text(
                text = "no apps match “${viewModel.query.text.trim()}”",
                style = DueNorthTheme.type.status,
                color = DueNorthTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.ContentPaddingTop),
            )
            else -> AppList(
                state,
                entrance,
                pinned = pinned,
                quickAccess = remember(quickAccess) { quickAccess.map { it.settingsKey }.toSet() },
                onLaunch = { app, bounds -> choose(app, bounds) },
                tapLabel = if (pickForQuickAccess) "add to quick access" else "open",
                onHold = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
            )
        }
    }
}

@Composable
private fun AppList(
    state: AllAppsUiState,
    entrance: Entrance,
    pinned: Set<String>,
    quickAccess: Set<String>,
    onLaunch: (app: LaunchableApp, bounds: LaunchBounds) -> Unit,
    onHold: () -> Unit,
    tapLabel: String,
) {
    val listState = rememberLazyListState()
    // The app whose press-and-hold menu is open (by key), or null.
    var menuFor by remember { mutableStateOf<String?>(null) }
    // Row index for the entrance stagger: headers and apps both count, top to bottom.
    var row = 1
    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = DueNorthLayout.ContentPaddingBottom)) {
        state.sections.forEach { section ->
            val headerIndex = row++
            item(key = "header-${section.initial}", contentType = "header") {
                SectionLabel(section.initial, Modifier.entrance(entrance, headerIndex))
            }
            val firstAppIndex = row
            row += section.apps.size
            itemsIndexed(section.apps, key = { _, app -> app.key }, contentType = { _, _ -> "app" }) { i, app ->
                val bounds = remember { LaunchBounds() }
                val index = firstAppIndex + i
                // Where this app lives is data, so it's an accent status line. Change it
                // from the press-and-hold menu, and the line updates as the answer.
                val status = listOfNotNull(
                    "on home".takeIf { app.settingsKey in pinned },
                    "quick access".takeIf { app.settingsKey in quickAccess },
                ).joinToString(" · ").ifEmpty { null }
                // A Box so the menu (a popup) can anchor to this row.
                Box(
                    // animateItem: rows fade/slide into place when the filter changes.
                    Modifier
                        .animateItem()
                        .entrance(entrance, index)
                        .trackLaunchBounds(bounds),
                ) {
                    ListRow(
                        name = app.label.lowercase(),
                        status = status,
                        compact = true,
                        leading = { AppIconView(app) },
                        onClick = { onLaunch(app, bounds) },
                        onClickLabel = tapLabel,
                        onLongClick = {
                            onHold()
                            menuFor = app.key
                        },
                        onLongClickLabel = "more options",
                    )
                    if (menuFor == app.key) AppContextMenu(app, onDismiss = { menuFor = null })
                }
            }
        }
    }
}
