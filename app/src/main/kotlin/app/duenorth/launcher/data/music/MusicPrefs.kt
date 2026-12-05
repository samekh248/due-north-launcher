package app.duenorth.launcher.data.music

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Where the music library comes from. Picked once on the music first-run
 * screen; changeable later.
 *
 *   Unset   → first run: show the choices
 *   Files   → Android's music index (MediaStore). Needs READ_MEDIA_AUDIO.
 *   Folder  → one folder the user picked in Android's folder picker
 *             (Storage Access Framework). Needs no permission at all.
 */
enum class MusicSourceKind { Unset, Files, Folder }

data class MusicSourceChoice(val kind: MusicSourceKind, val folderUri: String?)

/**
 * The music player's own small settings file, separate from the launcher
 * settings so the two features can evolve independently.
 */
private val Context.musicDataStore: DataStore<Preferences> by preferencesDataStore(name = "music")

class MusicPrefs(context: Context) {
    private val store = context.applicationContext.musicDataStore

    val source: Flow<MusicSourceChoice> = store.data.map { prefs ->
        MusicSourceChoice(
            kind = prefs[KIND]?.let { runCatching { MusicSourceKind.valueOf(it) }.getOrNull() } ?: MusicSourceKind.Unset,
            folderUri = prefs[FOLDER],
        )
    }

    suspend fun setSource(kind: MusicSourceKind, folderUri: String? = null) {
        store.edit { prefs ->
            prefs[KIND] = kind.name
            if (folderUri != null) prefs[FOLDER] = folderUri else prefs.remove(FOLDER)
        }
    }

    private companion object {
        val KIND = stringPreferencesKey("source")
        val FOLDER = stringPreferencesKey("folder_uri")
    }
}
