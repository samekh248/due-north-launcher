package app.duenorth.launcher.feature.allapps

import android.graphics.Rect
import android.os.Bundle
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.duenorth.launcher.data.apps.AppGrouping
import app.duenorth.launcher.data.apps.AppSection
import app.duenorth.launcher.data.apps.AppsRepository
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.settings.SavedList
import app.duenorth.launcher.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Everything the all-apps screen draws. */
data class AllAppsUiState(
    val loading: Boolean = true,
    val sections: List<AppSection> = emptyList(),
) {
    val firstApp: LaunchableApp? get() = sections.firstOrNull()?.apps?.firstOrNull()
}

/**
 * A ViewModel survives screen rotation and holds a screen's state and logic,
 * so the composable only draws. (Similar to a controller or a store slice.)
 */
class AllAppsViewModel(
    private val appsRepository: AppsRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    /**
     * The search field's text. TextFieldState is Compose's state-based text
     * model: the field edits it directly and synchronously as you type, so
     * typing never lags or loses the cursor, and we just observe it.
     */
    val query = TextFieldState()

    val uiState: StateFlow<AllAppsUiState> =
        combine(appsRepository.apps, snapshotFlow { query.text.toString() }) { apps, q ->
            if (apps == null) return@combine AllAppsUiState(loading = true)
            val needle = q.trim()
            val matches = if (needle.isEmpty()) apps else apps.filter { it.label.contains(needle, ignoreCase = true) }
            AllAppsUiState(
                loading = false,
                sections = AppGrouping.group(matches, label = { it.label }).map { (initial, list) -> AppSection(initial, list) },
            )
        }
            .flowOn(Dispatchers.Default) // sorting/grouping off the main thread
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AllAppsUiState())

    /** Settings keys of the apps pinned to home, so their rows can say "on home". */
    val pinned: StateFlow<Set<String>> = settingsRepository.settings
        .map { it?.pinnedApps.orEmpty().toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Press and hold in all apps: pins the app to home, or unpins it. Optimistic, like every setting. */
    fun togglePinned(app: LaunchableApp) =
        settingsRepository.update { it.copy(pinnedApps = SavedList.toggle(it.pinnedApps, app.settingsKey)) }

    fun launch(app: LaunchableApp, sourceBounds: Rect? = null, options: Bundle? = null): Boolean =
        appsRepository.launch(app, sourceBounds, options)
}
