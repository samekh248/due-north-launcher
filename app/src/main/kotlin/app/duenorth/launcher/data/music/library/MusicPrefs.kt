package app.duenorth.launcher.data.music.library

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Where the music library comes from. Picked on the music first-run screen.
 *
 *   Unset   → first run: show the choices
 *   Files   → Android's music index (MediaStore). Needs READ_MEDIA_AUDIO.
 *
 * An enum (not a Boolean) so more sources can join later without a migration.
 */
enum class MusicSourceKind { Unset, Files }

/**
 * The music player's own small settings file, separate from the launcher
 * settings so the two features can evolve independently.
 */
private val Context.musicDataStore: DataStore<Preferences> by preferencesDataStore(name = "music")

class MusicPrefs(context: Context) {
    private val store = context.applicationContext.musicDataStore

    val source: Flow<MusicSourceKind> = store.data.map { prefs ->
        prefs[KIND]?.let { runCatching { MusicSourceKind.valueOf(it) }.getOrNull() } ?: MusicSourceKind.Unset
    }

    suspend fun setSource(kind: MusicSourceKind) {
        store.edit { prefs -> prefs[KIND] = kind.name }
    }

    private companion object {
        val KIND = stringPreferencesKey("source")
    }
}
