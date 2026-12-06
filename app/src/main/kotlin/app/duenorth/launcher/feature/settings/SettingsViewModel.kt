package app.duenorth.launcher.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.duenorth.launcher.data.background.BackgroundImageRepository
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.SettingsBackup
import app.duenorth.launcher.data.settings.SettingsRepository
import app.duenorth.launcher.data.status.CalendarRepository
import app.duenorth.launcher.data.status.NotificationStatusRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Shared by the settings list, each category, and settings search.
 * Thin on purpose: the repository already keeps state in memory and saves
 * optimistically, so there's nothing to cache or wait for here.
 */
class SettingsViewModel(
    private val repository: SettingsRepository,
    private val backup: SettingsBackup,
    private val background: BackgroundImageRepository,
    private val notifications: NotificationStatusRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    val settings: StateFlow<LauncherSettings?> = repository.settings

    private val _access = MutableStateFlow(readAccess())

    /** Notification + calendar access. The system owns these, so we re-read them on resume. */
    val access: StateFlow<AccessState> = _access.asStateFlow()

    private val _backupStatus = MutableStateFlow<String?>(null)

    /** Replaces the "backup layout" description after a save or restore ("saved · 12:04"). */
    val backupStatus: StateFlow<String?> = _backupStatus.asStateFlow()

    private val _backgroundStatus = MutableStateFlow<String?>(null)

    /** Replaces the "background image" description while a photo is being applied, or if it fails. */
    val backgroundStatus: StateFlow<String?> = _backgroundStatus.asStateFlow()

    /** Copies the picked photo in, then switches to it. Takes a moment for a large photo. */
    fun setBackground(uri: Uri) {
        viewModelScope.launch {
            _backgroundStatus.value = "applying your photo…"
            val version = background.import(uri)
            if (version == null) {
                _backgroundStatus.value = "couldn't open that photo"
            } else {
                _backgroundStatus.value = null
                repository.update { it.copy(backgroundImage = version) }
            }
        }
    }

    /** Optimistic: the photo fades away now; the file is deleted after. */
    fun clearBackground() {
        repository.update { it.copy(backgroundImage = 0L) }
        _backgroundStatus.value = null
        viewModelScope.launch { background.clear() }
    }

    /** Example: `update { it.copy(highContrast = !it.highContrast) }`. Visible on the very next frame. */
    fun update(transform: (LauncherSettings) -> LauncherSettings) = repository.update(transform)

    fun refreshAccess() {
        _access.value = readAccess()
    }

    fun notificationAccessIntent() = notifications.accessSettingsIntent()

    fun backupTo(uri: Uri) {
        val current = settings.value ?: return
        viewModelScope.launch {
            val ok = backup.write(uri, current)
            _backupStatus.value = if (ok) "saved · ${now()}" else "couldn't save to that file"
        }
    }

    fun restoreFrom(uri: Uri) {
        viewModelScope.launch {
            val restored = backup.read(uri)
            if (restored == null) {
                _backupStatus.value = "that file isn't a due north backup"
            } else {
                // Optimistic: everything changes this frame. The photo isn't in the backup file, so keep the current one.
                val keepPhoto = settings.value?.backgroundImage ?: 0L
                repository.replaceAll(restored.copy(backgroundImage = keepPhoto))
                _backupStatus.value = "restored · ${now()}"
            }
        }
    }

    private fun readAccess() = AccessState(notifications = notifications.isAccessGranted(), calendar = calendar.hasPermission())

    private fun now(): String = LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm"))
}
