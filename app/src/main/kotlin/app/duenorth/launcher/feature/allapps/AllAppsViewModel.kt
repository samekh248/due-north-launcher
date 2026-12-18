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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Everything the all-apps screen draws. */
data class AllAppsUiState(
    val loading: Boolean = true,
    /** The apps you can see, A–Z under their letters. Hidden apps are never in here. */
    val sections: List<AppSection> = emptyList(),
    /** How many apps you've hidden (that are still installed). 0 = no "hidden apps" row at the end. */
    val hiddenCount: Int = 0,
    /** Your hidden apps, A–Z, but only while "show hidden apps" is open and you're not searching. */
    val hidden: List<LaunchableApp> = emptyList(),
    val showingHidden: Boolean = false,
    val searching: Boolean = false,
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

    /**
     * Whether the hidden apps are showing at the end of the list. Starts closed
     * every time you open all apps, so they stay out of sight by default.
     */
    private val showHidden = MutableStateFlow(false)

    /** Settings keys of the apps you've hidden. */
    private val hiddenKeys = settingsRepository.settings
        .map { it?.hiddenApps.orEmpty().toSet() }
        .distinctUntilChanged()

    /*
     *   installed apps ──┐
     *   search text ─────┤
     *   hidden keys ─────┼──▶ combine ──▶ AllAppsUiState
     *   show hidden ─────┘
     *
     * Hidden apps are left out of the list *and* the search, so nobody finds
     * them by typing. They're only reachable from the "hidden apps" row.
     */
    val uiState: StateFlow<AllAppsUiState> =
        combine(appsRepository.apps, snapshotFlow { query.text.toString() }, hiddenKeys, showHidden) { apps, q, hiddenKeys, showHidden ->
            if (apps == null) return@combine AllAppsUiState(loading = true)
            val (hidden, visible) = apps.partition { it.settingsKey in hiddenKeys }
            val needle = q.trim()
            val searching = needle.isNotEmpty()
            val matches = if (!searching) visible else visible.filter { it.label.contains(needle, ignoreCase = true) }
            AllAppsUiState(
                loading = false,
                sections = AppGrouping.group(matches, label = { it.label }).map { (initial, list) -> AppSection(initial, list) },
                hiddenCount = hidden.size,
                hidden = if (showHidden && !searching) hidden.sortedBy { it.label.lowercase() } else emptyList(),
                showingHidden = showHidden,
                searching = searching,
            )
        }
            .flowOn(Dispatchers.Default) // sorting/grouping off the main thread
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AllAppsUiState())

    /** Settings keys of the apps pinned to home, so their rows can say "on home". */
    val pinned: StateFlow<Set<String>> = settingsRepository.settings
        .map { it?.pinnedApps.orEmpty().toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** The "hidden apps" row at the end of the list: shows them, or tucks them away again. */
    fun toggleShowHidden() = showHidden.update { !it }

    /**
     * Press and hold › hide from all apps (or unhide). Optimistic, like every
     * setting: the row fades out of the list this frame and saves in the background.
     */
    fun toggleHidden(app: LaunchableApp) =
        settingsRepository.update { it.copy(hiddenApps = SavedList.toggle(it.hiddenApps, app.settingsKey)) }

    fun launch(app: LaunchableApp, sourceBounds: Rect? = null, options: Bundle? = null): Boolean =
        appsRepository.launch(app, sourceBounds, options)
}
