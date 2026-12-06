package app.duenorth.launcher.feature.allapps

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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

/**
 * All apps, A–Z, with a filter field on top. Opened by the circled arrow, or
 * by the search button (then the field is focused and the keyboard shows).
 * Pressing "go" on the keyboard opens the first match.
 */
@Composable
fun AllAppsScreen(focusSearch: Boolean, modifier: Modifier = Modifier) {
    val container = appContainer()
    val viewModel: AllAppsViewModel = viewModel { AllAppsViewModel(container.appsRepository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val entrance = rememberEntrance()

    SearchWithList(
        modifier = modifier.padding(horizontal = DueNorthLayout.ContentPadding),
        search = {
            SearchField(
                state = viewModel.query,
                placeholder = "search apps",
                autoFocus = focusSearch,
                imeAction = ImeAction.Go,
                onAction = {
                    state.firstApp?.let { app ->
                        keyboard?.hide()
                        viewModel.launch(app)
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
            else -> AppList(state, entrance, onLaunch = { app, bounds ->
                viewModel.launch(app, bounds.toAndroidRect(), clipRevealOptions(view, bounds))
            })
        }
    }
}

@Composable
private fun AppList(
    state: AllAppsUiState,
    entrance: Entrance,
    onLaunch: (app: LaunchableApp, bounds: LaunchBounds) -> Unit,
) {
    val listState = rememberLazyListState()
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
                ListRow(
                    name = app.label.lowercase(),
                    compact = true,
                    leading = { AppIconView(app) },
                    onClick = { onLaunch(app, bounds) },
                    onClickLabel = "open",
                    // animateItem: rows fade/slide into place when the filter changes.
                    modifier = Modifier
                        .animateItem()
                        .entrance(entrance, index)
                        .trackLaunchBounds(bounds),
                )
            }
        }
    }
}
