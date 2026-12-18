package app.duenorth.launcher.feature.allapps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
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
 * Hiding apps: press and hold › hide from all apps. The row fades out of the
 * list (and out of search). If any are hidden, one quiet row at the very end
 * says how many; tap it and they unfold below, where holding one offers
 * "unhide". Settings › home › hidden apps lists them too.
 *
 *   A  ·  B  ·  …  ·  Z
 *   show hidden apps        ← tap
 *   3 apps
 *   HIDDEN
 *   [icon] bank             ← hold › unhide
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
            // Only when searching: with no search, the "hidden apps" row still has somewhere to live.
            state.sections.isEmpty() && state.searching -> Text(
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
                onToggleShowHidden = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    viewModel.toggleShowHidden()
                },
                onToggleHidden = { app ->
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    viewModel.toggleHidden(app)
                },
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
    onToggleShowHidden: () -> Unit,
    onToggleHidden: (LaunchableApp) -> Unit,
) {
    val listState = rememberLazyListState()
    // The app whose press-and-hold menu is open (by key), or null.
    var menuFor by remember { mutableStateOf<String?>(null) }
    // Row index for the entrance stagger: headers and apps both count, top to bottom.
    var row = 1

    // One app's row: the same in the A–Z list and under HIDDEN.
    @Composable
    fun AppRow(app: LaunchableApp, hidden: Boolean, modifier: Modifier) {
        val bounds = remember { LaunchBounds() }
        // Where this app lives is data, so it's an accent status line. Change it
        // from the press-and-hold menu, and the line updates as the answer.
        val status = listOfNotNull(
            "on home".takeIf { app.settingsKey in pinned },
            "quick access".takeIf { app.settingsKey in quickAccess },
        ).joinToString(" · ").ifEmpty { null }
        // A Box so the menu (a popup) can anchor to this row.
        // animateItem (in [modifier]): rows fade/slide into place when the filter changes.
        Box(modifier.trackLaunchBounds(bounds)) {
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
            if (menuFor == app.key) {
                AppContextMenu(
                    app,
                    onDismiss = { menuFor = null },
                    // Only all apps can hide an app: it's this list it hides from.
                    extra = listOf(
                        ContextMenuItem(if (hidden) "unhide" else "hide from all apps") { onToggleHidden(app) },
                    ),
                )
            }
        }
    }

    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = DueNorthLayout.ContentPaddingBottom)) {
        state.sections.forEach { section ->
            val headerIndex = row++
            item(key = "header-${section.initial}", contentType = "header") {
                SectionLabel(section.initial, Modifier.entrance(entrance, headerIndex))
            }
            val firstAppIndex = row
            row += section.apps.size
            itemsIndexed(section.apps, key = { _, app -> app.key }, contentType = { _, _ -> "app" }) { i, app ->
                AppRow(
                    app,
                    hidden = false,
                    modifier = Modifier.animateItem().entrance(entrance, firstAppIndex + i),
                )
            }
        }
        // The way back to hidden apps: one quiet row at the very end, never while searching.
        if (state.hiddenCount > 0 && !state.searching) {
            item(key = "hidden-toggle", contentType = "hidden-toggle") {
                ListRow(
                    name = if (state.showingHidden) "tuck hidden apps away" else "show hidden apps",
                    // How many is data, so it's the accent line.
                    status = if (state.hiddenCount == 1) "1 app" else "${state.hiddenCount} apps",
                    compact = true,
                    onClick = onToggleShowHidden,
                    onClickLabel = if (state.showingHidden) "hide the list" else "show them",
                    modifier = Modifier.animateItem().entrance(entrance, row),
                )
            }
            if (state.hidden.isNotEmpty()) {
                item(key = "header-hidden", contentType = "header") {
                    SectionLabel("hidden", Modifier.animateItem())
                }
                // Same keys as in the A–Z list, so "unhide" slides the row back up to its letter.
                items(state.hidden, key = { app -> app.key }, contentType = { "app" }) { app ->
                    AppRow(app, hidden = true, modifier = Modifier.animateItem())
                }
            }
        }
    }
}
