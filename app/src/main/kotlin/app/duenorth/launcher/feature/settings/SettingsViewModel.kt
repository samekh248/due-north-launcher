package app.duenorth.launcher.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.duenorth.launcher.data.apps.AppsRepository
import app.duenorth.launcher.data.apps.DefaultLauncher
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.background.BackgroundImageRepository
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.SavedList
import app.duenorth.launcher.data.settings.SettingsBackup
import app.duenorth.launcher.data.settings.SettingsRepository
import app.duenorth.launcher.data.status.CalendarRepository
import app.duenorth.launcher.data.status.NotificationStatusRepository
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    private val defaultLauncher: DefaultLauncher,
    apps: AppsRepository,
) : ViewModel() {

    val settings: StateFlow<LauncherSettings?> = repository.settings

    private val _access = MutableStateFlow(readAccess())

    /** Notification + calendar access, and whether we're the home app. The system owns these, so we re-read them on resume. */
    val access: StateFlow<AccessState> = _access.asStateFlow()

    private val _backupStatus = MutableStateFlow<String?>(null)

    /** Replaces the "backup layout" description after a save or restore ("saved · 12:04"). */
    val backupStatus: StateFlow<String?> = _backupStatus.asStateFlow()

    private val _backgroundStatus = MutableStateFlow<String?>(null)

    /** Replaces the "background image" description while a photo is being applied, or if it fails. */
    val backgroundStatus: StateFlow<String?> = _backgroundStatus.asStateFlow()

    private val showAllApps = MutableStateFlow(false)
    private val addingMessenger = MutableStateFlow(false)
    private val addingPin = MutableStateFlow(false)
    private val addingShortcut = MutableStateFlow(false)

    /** settings › home screen: whose home you're changing (null = the mode you're in). */
    private val editingModeId = MutableStateFlow<String?>(null)

    /** settings › modes: the mode whose options are open, if any. */
    private val openModeId = MutableStateFlow<String?>(null)

    /** Which modes settings is working on, plus the taps that change that. */
    val modes: StateFlow<ModeOptions> =
        combine(editingModeId, openModeId) { editing, open ->
            ModeOptions(
                editingId = editing,
                onEdit = { editingModeId.value = it },
                openId = open,
                onOpen = { openModeId.value = it },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ModeOptions())

    /** Installed apps, A–Z, each once (the same app can be in the personal and work profile). */
    private val installedSorted = apps.apps.map { installed ->
        installed.orEmpty().distinctBy { it.settingsKey }.sortedBy { it.label.lowercase() }
    }

    /**
     * settings › home › messaging apps: your messengers plus the apps you could add.
     *
     *   settings ──────────┐
     *   installed apps ────┤
     *   messenger pkgs ────┼──▶ combine ──▶ MessagingOptions
     *   "add a messenger" ─┤
     *   "show every app" ──┘
     *
     * Any of them changing (including an app being installed) rebuilds it.
     */
    val messaging: StateFlow<MessagingOptions> =
        combine(repository.settings, installedSorted, apps.messengerPackages, addingMessenger, showAllApps) { settings, all, messengers, adding, showAll ->
            val chosen = SavedList.resolve(settings?.messagingApps.orEmpty(), all) { it.settingsKey }
            val notChosen = all - chosen.toSet()
            val (suggested, others) = notChosen.partition { it.componentName.packageName in messengers }
            MessagingOptions(
                chosen = chosen,
                adding = adding,
                onToggleAdding = { addingMessenger.update { !it } },
                suggested = if (adding) suggested else emptyList(),
                others = if (adding && showAll) others else emptyList(),
                showingAll = showAll,
                onToggleShowAll = { showAllApps.update { !it } },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, MessagingOptions())

    /** settings › home › pinned apps: your pins, plus every other app while "pin an app" is open. */
    val pinned: StateFlow<PinnedOptions> =
        combine(repository.settings, installedSorted, addingPin, editingModeId) { settings, all, adding, editing ->
            val chosen = SavedList.resolve(settings?.modeOrActive(editing)?.pinnedApps.orEmpty(), all) { it.settingsKey }
            PinnedOptions(
                chosen = chosen,
                adding = adding,
                onToggleAdding = { addingPin.update { !it } },
                addable = if (adding) all - chosen.toSet() else emptyList(),
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, PinnedOptions())

    /** settings › home › quick access: your shortcuts, plus every other app while "add an app" is open. */
    val arrowShortcuts: StateFlow<ArrowShortcutOptions> =
        combine(repository.settings, installedSorted, addingShortcut, editingModeId) { settings, all, adding, editing ->
            val chosen = SavedList.resolve(settings?.modeOrActive(editing)?.quickAccess.orEmpty(), all) { it.settingsKey }
            ArrowShortcutOptions(
                chosen = chosen,
                adding = adding,
                onToggleAdding = { addingShortcut.update { !it } },
                addable = if (adding) all - chosen.toSet() else emptyList(),
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ArrowShortcutOptions())

    /** settings › home › hidden apps: the installed apps you've hidden from all apps, A–Z. */
    val hidden: StateFlow<List<LaunchableApp>> =
        combine(repository.settings, installedSorted) { settings, all ->
            val keys = settings?.hiddenApps.orEmpty().toSet()
            all.filter { it.settingsKey in keys }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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

    /**
     * True once the "make due north your home app?" dialog came back with no.
     * Android stops showing that dialog after two no's, so from then on a tap
     * opens the system's home-app page instead (where the user can always choose).
     */
    var homeRoleDeclined = false
        private set

    /** Called when the role dialog closes. */
    fun onHomeRoleResult() {
        refreshAccess()
        if (!_access.value.defaultHome) homeRoleDeclined = true
    }

    /** The dialog to ask for, or null when we should open the system page instead. */
    fun homeRoleRequestIntent(): Intent? = if (homeRoleDeclined) null else defaultLauncher.requestIntent()

    fun homeSettingsIntent() = defaultLauncher.homeSettingsIntent()

    fun defaultAppsIntent() = defaultLauncher.defaultAppsIntent()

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

    private fun readAccess() = AccessState(
        notifications = notifications.isAccessGranted(),
        calendar = calendar.hasPermission(),
        defaultHome = defaultLauncher.isDefault(),
    )

    private fun now(): String = LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm"))
}
