package app.duenorth.launcher.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.duenorth.launcher.core.designsystem.AccentColor
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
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
) {
    private val scope = CoroutineScope(appScope.coroutineContext + Dispatchers.Main.immediate)

    private val state = MutableStateFlow<LauncherSettings?>(null)

    /** Current settings; null only until the file has been read once (a few ms after start). */
    val settings: StateFlow<LauncherSettings?> = state.asStateFlow()

    /** Last value confirmed on disk: what we roll back to if a save fails. */
    private var onDisk: LauncherSettings? = null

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
                .map { prefs -> prefs.toSettings() }
                .collect { fromDisk ->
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
        this[Keys.accent] = s.accent.name
        this[Keys.iconColor] = s.iconColor.name
        this[Keys.showStatusLines] = s.showStatusLines
        this[Keys.showGhostWord] = s.showGhostWord
        this[Keys.marqueeText] = s.marqueeText
        this[Keys.showGlow] = s.showGlow
        this[Keys.messagingApps] = SavedList.encode(s.messagingApps)
        this[Keys.hiddenHomeRows] = SavedList.encode(s.hiddenHomeRows.sorted())
        this[Keys.pinnedApps] = SavedList.encode(s.pinnedApps)
        this[Keys.arrowShortcuts] = SavedList.encode(s.arrowShortcuts)
        this[Keys.arrowShortcutsOn] = s.arrowShortcutsOn
        this[Keys.musicShortcuts] = SavedList.encode(s.musicShortcuts)
        this[Keys.glowDrift] = s.glowDrift
        this[Keys.albumArtBackground] = s.albumArtBackground
        this[Keys.backgroundImage] = s.backgroundImage
        this[Keys.glass] = s.glass.name
        this[Keys.musicOnly] = s.musicOnly
        this[Keys.musicOnHome] = s.musicOnHome
        this[Keys.onlineAlbumArt] = s.onlineAlbumArt
        this[Keys.onlineLyrics] = s.onlineLyrics
        this[Keys.plexOffline] = s.plexOffline
        this[Keys.textSize] = s.textSize.name
        this[Keys.reduceMotion] = s.reduceMotion
        this[Keys.hand] = s.hand.name
        this[Keys.highContrast] = s.highContrast
    }

    private fun Preferences.toSettings(): LauncherSettings {
        val defaults = LauncherSettings()
        return LauncherSettings(
            themeMode = enumOrDefault(this[Keys.themeMode], defaults.themeMode),
            accent = enumOrDefault(this[Keys.accent], defaults.accent),
            iconColor = enumOrDefault(this[Keys.iconColor], defaults.iconColor),
            showStatusLines = this[Keys.showStatusLines] ?: defaults.showStatusLines,
            showGhostWord = this[Keys.showGhostWord] ?: defaults.showGhostWord,
            marqueeText = this[Keys.marqueeText] ?: defaults.marqueeText,
            showGlow = this[Keys.showGlow] ?: defaults.showGlow,
            messagingApps = SavedList.decode(this[Keys.messagingApps]),
            hiddenHomeRows = SavedList.decode(this[Keys.hiddenHomeRows]).toSet(),
            pinnedApps = SavedList.decode(this[Keys.pinnedApps]),
            arrowShortcuts = SavedList.decode(this[Keys.arrowShortcuts]),
            arrowShortcutsOn = this[Keys.arrowShortcutsOn] ?: defaults.arrowShortcutsOn,
            musicShortcuts = SavedList.decode(this[Keys.musicShortcuts]),
            glowDrift = this[Keys.glowDrift] ?: defaults.glowDrift,
            albumArtBackground = this[Keys.albumArtBackground] ?: defaults.albumArtBackground,
            backgroundImage = this[Keys.backgroundImage] ?: defaults.backgroundImage,
            glass = enumOrDefault(this[Keys.glass], defaults.glass),
            musicOnly = this[Keys.musicOnly] ?: defaults.musicOnly,
            musicOnHome = this[Keys.musicOnHome] ?: defaults.musicOnHome,
            onlineAlbumArt = this[Keys.onlineAlbumArt] ?: defaults.onlineAlbumArt,
            onlineLyrics = this[Keys.onlineLyrics] ?: defaults.onlineLyrics,
            plexOffline = this[Keys.plexOffline] ?: defaults.plexOffline,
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
        val showStatusLines = booleanPreferencesKey("show_status_lines")
        val showGhostWord = booleanPreferencesKey("show_ghost_word")
        val marqueeText = stringPreferencesKey("marquee_text")
        val showGlow = booleanPreferencesKey("show_glow")
        val messagingApps = stringPreferencesKey("messaging_apps")
        val hiddenHomeRows = stringPreferencesKey("hidden_home_rows")
        val pinnedApps = stringPreferencesKey("pinned_apps")
        val arrowShortcuts = stringPreferencesKey("arrow_shortcuts")
        val arrowShortcutsOn = booleanPreferencesKey("arrow_shortcuts_on")
        val musicShortcuts = stringPreferencesKey("music_shortcuts")
        val glowDrift = booleanPreferencesKey("glow_drift")
        val albumArtBackground = booleanPreferencesKey("album_art_background")
        val backgroundImage = longPreferencesKey("background_image")
        val glass = stringPreferencesKey("glass")
        val musicOnly = booleanPreferencesKey("music_only")
        val musicOnHome = booleanPreferencesKey("music_on_home")
        val onlineAlbumArt = booleanPreferencesKey("online_album_art")
        val onlineLyrics = booleanPreferencesKey("online_lyrics")
        val plexOffline = booleanPreferencesKey("plex_offline")
        val textSize = stringPreferencesKey("text_size")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val hand = stringPreferencesKey("hand")
        val highContrast = booleanPreferencesKey("high_contrast")
    }
}
