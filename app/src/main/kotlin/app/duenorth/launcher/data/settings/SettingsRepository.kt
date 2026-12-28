package app.duenorth.launcher.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.IconColor
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * One DataStore file per app, created lazily. `by preferencesDataStore`
 * guarantees a single instance (two instances on one file would corrupt it).
 * The file lives in the app's private storage: no other app can read it.
 */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * The only class that knows how settings are stored. Screens read [settings]
 * and call [update]; they never touch keys or files.
 *
 * It's an *optimistic* store:
 *
 *   tap ──▶ update() ──▶ in-memory state changes NOW ──▶ UI redraws this frame
 *                    └──▶ save to disk in the background (DataStore)
 *                              └─ if the save fails, roll back to what's on disk
 *
 * So a switch flips the instant you touch it, however slow the storage is.
 * All state changes happen on the main thread, so there are no races to reason about.
 */
class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
    appScope: CoroutineScope,
    /**
     * How many times the phone has started (Android's BOOT_COUNT), or null if
     * unknown. When it differs from the last one we saw, the phone restarted,
     * so we go back to your default mode. No permission needed to read it.
     */
    private val bootCount: Int? = null,
) {
    private val scope = CoroutineScope(appScope.coroutineContext + Dispatchers.Main.immediate)

    private val state = MutableStateFlow<LauncherSettings?>(null)

    /** Current settings; null only until the file has been read once (a few ms after start). */
    val settings: StateFlow<LauncherSettings?> = state.asStateFlow()

    /** Last value confirmed on disk: what we roll back to if a save fails. */
    private var onDisk: LauncherSettings? = null

    /** Set after the first read, once we've checked whether the phone restarted. */
    private var checkedBoot = false

    /** True while the in-memory value is ahead of the disk. */
    private var unsaved = false

    /** "Please save". CONFLATED: ten quick taps become one write of the latest value. */
    private val saveRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        // Reader: load from disk (and pick up any external change).
        scope.launch {
            dataStore.data
                // A corrupt or unreadable file shouldn't brick the launcher: fall back to defaults.
                .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
                .collect { prefs ->
                    var fromDisk = prefs.toSettings()
                    // First read since the launcher started: if the phone restarted
                    // since we last ran, start in your default mode.
                    if (!checkedBoot) {
                        checkedBoot = true
                        val lastBoot = prefs[Keys.lastBootCount]
                        if (bootCount != null && lastBoot != bootCount) {
                            val restarted = lastBoot != null // null: first run since modes arrived
                            if (restarted) fromDisk = fromDisk.copy(activeModeId = fromDisk.defaultModeId)
                            val startIn = fromDisk.activeModeId
                            launch {
                                dataStore.edit {
                                    it[Keys.lastBootCount] = bootCount
                                    if (restarted) it[Keys.activeMode] = startIn
                                }
                            }
                        }
                    }
                    onDisk = fromDisk
                    if (!unsaved) state.value = fromDisk // never overwrite a newer optimistic value
                }
        }
        // Writer: persists the latest in-memory value, one write at a time.
        scope.launch {
            for (request in saveRequests) {
                val toSave = state.value ?: continue
                try {
                    dataStore.edit { prefs -> prefs.write(toSave) }
                    if (state.value == toSave) unsaved = false
                } catch (e: IOException) {
                    Log.w(TAG, "Couldn't save settings; rolling back", e)
                    unsaved = false
                    state.value = onDisk
                }
            }
        }
    }

    /** Replaces every setting at once (restoring a backup). Same optimistic path as [update]. */
    fun replaceAll(settings: LauncherSettings) = update { settings }

    /** Example: `update { it.copy(highContrast = true) }`. Applies immediately; saves in the background. */
    fun update(transform: (LauncherSettings) -> LauncherSettings) {
        val current = state.value ?: return // not loaded yet: nothing sensible to change
        state.value = transform(current)
        unsaved = true
        saveRequests.trySend(Unit)
    }

    private fun MutablePreferences.write(s: LauncherSettings) {
        this[Keys.themeMode] = s.themeMode.name
        this[Keys.accent] = s.accent.key
        this[Keys.iconColor] = s.iconColor.key
        this[Keys.customColors] = CustomColors.encode(s.customColors)
        this[Keys.showStatusLines] = s.showStatusLines
        this[Keys.showGhostWord] = s.showGhostWord
        this[Keys.marqueeText] = s.marqueeText
        this[Keys.showGlow] = s.showGlow
        this[Keys.matrixText] = s.matrixText
        this[Keys.messagingApps] = SavedList.encode(s.messagingApps)
        this[Keys.hiddenApps] = SavedList.encode(s.hiddenApps)
        // Rows, pins and quick access now live inside each mode. The old keys
        // (hidden_home_rows, pinned_apps…) are left as they were, unused, so
        // going back to the previous version still finds your home intact.
        this[Keys.modes] = ModesJson.encode(s.modes)
        this[Keys.activeMode] = s.activeModeId
        this[Keys.defaultMode] = s.defaultModeId
        this[Keys.glowDrift] = s.glowDrift
        this[Keys.albumArtBackground] = s.albumArtBackground
        this[Keys.backgroundImage] = s.backgroundImage
        this[Keys.glass] = s.glass.name
        this[Keys.musicOnHome] = s.musicOnHome
        this[Keys.onlineAlbumArt] = s.onlineAlbumArt
        this[Keys.onlineLyrics] = s.onlineLyrics
        this[Keys.plexOffline] = s.plexOffline
        this[Keys.downloadLimitGb] = s.downloadLimitGb
        this[Keys.textSize] = s.textSize.name
        this[Keys.reduceMotion] = s.reduceMotion
        this[Keys.hand] = s.hand.name
        this[Keys.highContrast] = s.highContrast
    }

    private fun Preferences.toSettings(): LauncherSettings {
        val defaults = LauncherSettings()
        // Saved before modes existed? Build them once from the old keys (Modes.fromLegacy).
        val saved = ModesJson.decode(this[Keys.modes])
        val migrated = if (saved == null) {
            Modes.fromLegacy(
                hiddenHomeRows = SavedList.decode(this[Keys.hiddenHomeRows]).toSet(),
                pinnedApps = SavedList.decode(this[Keys.pinnedApps]),
                quickAccess = SavedList.decode(this[Keys.arrowShortcuts]),
                quickAccessOn = this[Keys.arrowShortcutsOn] ?: true,
                musicShortcuts = SavedList.decode(this[Keys.musicShortcuts]),
                musicOnly = this[Keys.musicOnly] ?: false,
            )
        } else {
            Modes.Migrated(saved, this[Keys.activeMode] ?: defaults.activeModeId, this[Keys.defaultMode] ?: defaults.defaultModeId)
        }
        return LauncherSettings(
            themeMode = enumOrDefault(this[Keys.themeMode], defaults.themeMode),
            accent = AccentColor.fromKey(this[Keys.accent]) ?: defaults.accent,
            iconColor = IconColor.fromKey(this[Keys.iconColor]) ?: defaults.iconColor,
            customColors = CustomColors.decode(this[Keys.customColors]),
            showStatusLines = this[Keys.showStatusLines] ?: defaults.showStatusLines,
            showGhostWord = this[Keys.showGhostWord] ?: defaults.showGhostWord,
            marqueeText = this[Keys.marqueeText] ?: defaults.marqueeText,
            showGlow = this[Keys.showGlow] ?: defaults.showGlow,
            matrixText = this[Keys.matrixText] ?: defaults.matrixText,
            messagingApps = SavedList.decode(this[Keys.messagingApps]),
            hiddenApps = SavedList.decode(this[Keys.hiddenApps]),
            modes = migrated.modes,
            activeModeId = Modes.find(migrated.modes, migrated.activeId).id,
            defaultModeId = Modes.find(migrated.modes, migrated.defaultId).id,
            glowDrift = this[Keys.glowDrift] ?: defaults.glowDrift,
            albumArtBackground = this[Keys.albumArtBackground] ?: defaults.albumArtBackground,
            backgroundImage = this[Keys.backgroundImage] ?: defaults.backgroundImage,
            glass = enumOrDefault(this[Keys.glass], defaults.glass),
            musicOnHome = this[Keys.musicOnHome] ?: defaults.musicOnHome,
            onlineAlbumArt = this[Keys.onlineAlbumArt] ?: defaults.onlineAlbumArt,
            onlineLyrics = this[Keys.onlineLyrics] ?: defaults.onlineLyrics,
            plexOffline = this[Keys.plexOffline] ?: defaults.plexOffline,
            downloadLimitGb = this[Keys.downloadLimitGb] ?: defaults.downloadLimitGb,
            textSize = enumOrDefault(this[Keys.textSize], defaults.textSize),
            reduceMotion = this[Keys.reduceMotion] ?: defaults.reduceMotion,
            hand = enumOrDefault(this[Keys.hand], defaults.hand),
            highContrast = this[Keys.highContrast] ?: defaults.highContrast,
        )
    }

    /** Enums are stored by name. An unknown name (e.g. a removed accent) falls back safely. */
    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private companion object Keys {
        const val TAG = "SettingsRepository"
        val themeMode = stringPreferencesKey("theme_mode")
        val accent = stringPreferencesKey("accent")
        val iconColor = stringPreferencesKey("icon_color")
        val customColors = stringPreferencesKey("custom_colors")
        val showStatusLines = booleanPreferencesKey("show_status_lines")
        val showGhostWord = booleanPreferencesKey("show_ghost_word")
        val marqueeText = stringPreferencesKey("marquee_text")
        val showGlow = booleanPreferencesKey("show_glow")
        val matrixText = booleanPreferencesKey("matrix_text")
        val messagingApps = stringPreferencesKey("messaging_apps")
        val hiddenApps = stringPreferencesKey("hidden_apps")
        val hiddenHomeRows = stringPreferencesKey("hidden_home_rows")
        val pinnedApps = stringPreferencesKey("pinned_apps")
        val arrowShortcuts = stringPreferencesKey("arrow_shortcuts")
        val arrowShortcutsOn = booleanPreferencesKey("arrow_shortcuts_on")
        val musicShortcuts = stringPreferencesKey("music_shortcuts")
        val glowDrift = booleanPreferencesKey("glow_drift")
        val albumArtBackground = booleanPreferencesKey("album_art_background")
        val backgroundImage = longPreferencesKey("background_image")
        val glass = stringPreferencesKey("glass")
        // Before modes: read once to build them (Modes.fromLegacy), never written again.
        val musicOnly = booleanPreferencesKey("music_only")
        val modes = stringPreferencesKey("modes")
        val activeMode = stringPreferencesKey("active_mode")
        val defaultMode = stringPreferencesKey("default_mode")
        val lastBootCount = intPreferencesKey("last_boot_count")
        val musicOnHome = booleanPreferencesKey("music_on_home")
        val onlineAlbumArt = booleanPreferencesKey("online_album_art")
        val onlineLyrics = booleanPreferencesKey("online_lyrics")
        val plexOffline = booleanPreferencesKey("plex_offline")
        val downloadLimitGb = intPreferencesKey("download_limit_gb")
        val textSize = stringPreferencesKey("text_size")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val hand = stringPreferencesKey("hand")
        val highContrast = booleanPreferencesKey("high_contrast")
    }
}
