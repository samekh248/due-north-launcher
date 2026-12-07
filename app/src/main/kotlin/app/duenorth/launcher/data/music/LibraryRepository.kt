package app.duenorth.launcher.data.music

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the music screens should show. */
sealed interface LibraryState {
    /** First run, or access was taken away: show the "where's your music?" choices. */
    data class NeedsSource(val accessLost: Boolean) : LibraryState
    /** Reading the library (a database read: usually gone within a frame or two). */
    data object Loading : LibraryState
    data class Ready(val library: MusicLibrary) : LibraryState
}

/**
 * The music library. Screens collect [state]; it updates by itself when
 * files change.
 *
 *   MusicPrefs.source ─┐
 *   access granted? ───┴─▶ MediaStoreSource ─▶ MusicLibrary ─▶ state
 *
 * Kept warm for 5 s after the last screen stops watching, so hopping between
 * music screens never rescans.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(
    private val context: Context,
    private val prefs: MusicPrefs,
    private val scope: CoroutineScope,
    private val artwork: ArtworkLoader,
) {
    private val mediaStore = MediaStoreSource(context.contentResolver)

    /** Bumped when the app comes back to the front, to re-check permissions. */
    private val accessChecks = MutableStateFlow(0)

    val state: StateFlow<LibraryState> =
        combine(prefs.source, accessChecks) { choice, _ -> choice }
            .flatMapLatest { choice -> libraryFor(choice) }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), LibraryState.Loading)

    private fun libraryFor(choice: MusicSourceKind): Flow<LibraryState> = when (choice) {
        MusicSourceKind.Unset -> flowOf(LibraryState.NeedsSource(accessLost = false))
        MusicSourceKind.Files ->
            if (!hasAudioPermission()) {
                flowOf(LibraryState.NeedsSource(accessLost = true))
            } else {
                mediaStore.songs().map { songs ->
                    val library = MusicLibrary.from(songs)
                    // Tell the art loader each album's names, for online cover look-ups.
                    artwork.albumNames = library.albums.associate { it.artworkKey to ArtworkLoader.AlbumNames(it.artist, it.title) }
                    LibraryState.Ready(library)
                }
            }
    }

    fun hasAudioPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Call after the permission dialog closes, or when returning from Android settings. */
    fun recheckAccess() {
        accessChecks.value++
    }

    fun useMusicFiles() {
        scope.launch { prefs.setSource(MusicSourceKind.Files) }
        recheckAccess()
    }

    /** Back to the first-run screen. */
    fun resetSource() {
        scope.launch { prefs.setSource(MusicSourceKind.Unset) }
    }
}
