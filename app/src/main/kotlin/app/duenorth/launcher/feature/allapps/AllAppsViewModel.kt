package app.duenorth.launcher.feature.allapps

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.duenorth.launcher.data.apps.AppGrouping
import app.duenorth.launcher.data.apps.AppSection
import app.duenorth.launcher.data.apps.AppsRepository
import app.duenorth.launcher.data.apps.LaunchableApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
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
class AllAppsViewModel(private val appsRepository: AppsRepository) : ViewModel() {

    /**
     * The search text. It's Compose state (not a Flow) on purpose: text fields
     * must update synchronously as you type, or the cursor can jump.
     */
    var query by mutableStateOf("")
        private set

    val uiState: StateFlow<AllAppsUiState> =
        combine(appsRepository.apps, snapshotFlow { query }) { apps, q ->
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

    fun onQueryChange(newQuery: String) {
        query = newQuery
    }

    fun launch(app: LaunchableApp): Boolean = appsRepository.launch(app)
}
