package app.duenorth.launcher.feature.allapps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.components.SectionLabel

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

    Column(modifier) {
        SearchField(
            query = viewModel.query,
            onQueryChange = viewModel::onQueryChange,
            autoFocus = focusSearch,
            onGo = {
                state.firstApp?.let { app ->
                    keyboard?.hide()
                    viewModel.launch(app)
                }
            },
        )

        when {
            state.loading -> Unit // the list is kept warm, so this is a blink at most
            state.sections.isEmpty() -> Text(
                text = "no apps match “${viewModel.query.trim()}”",
                style = DueNorthTheme.type.status,
                color = DueNorthTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
            )
            else -> AppList(state, onLaunch = { viewModel.launch(it) })
        }
    }
}

@Composable
private fun AppList(state: AllAppsUiState, onLaunch: (app: app.duenorth.launcher.data.apps.LaunchableApp) -> Unit) {
    val listState = rememberLazyListState()
    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        state.sections.forEach { section ->
            item(key = "header-${section.initial}", contentType = "header") {
                SectionLabel(section.initial)
            }
            items(section.apps, key = { it.key }, contentType = { "app" }) { app ->
                ListRow(
                    name = app.label.lowercase(),
                    onClick = { onLaunch(app) },
                    onClickLabel = "open",
                    // Fades/slides rows into place when the filter changes.
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, autoFocus: Boolean, onGo: () -> Unit) {
    val colors = DueNorthTheme.colors
    val style = DueNorthTheme.type.switchWord.copy(color = colors.text)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) focusRequester.requestFocus() }

    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .focusRequester(focusRequester),
        decorationBox = { inner ->
            Box {
                if (query.isEmpty()) Text("search apps", style = style.copy(color = colors.textSecondary))
                inner()
            }
        },
    )
}
