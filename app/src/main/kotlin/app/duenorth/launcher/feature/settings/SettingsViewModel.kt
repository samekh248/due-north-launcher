package app.duenorth.launcher.feature.settings

import androidx.lifecycle.ViewModel
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.SettingsRepository
import kotlinx.coroutines.flow.StateFlow

/**
 * Shared shape for the settings list and each category screen.
 * Thin on purpose: the repository already keeps state in memory and saves
 * optimistically, so there's nothing to cache or wait for here.
 */
class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {

    val settings: StateFlow<LauncherSettings?> = repository.settings

    /** Example: `update { it.copy(highContrast = !it.highContrast) }`. Visible on the very next frame. */
    fun update(transform: (LauncherSettings) -> LauncherSettings) = repository.update(transform)
}
