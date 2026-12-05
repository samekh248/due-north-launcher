package app.duenorth.launcher.data.music

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the music screens should show. */
sealed interface LibraryState {
    /** First run, or access was taken away: show the "where's your music?" choices. */
    data class NeedsSource(val accessLost: Boolean) : LibraryState
    /** Reading the library (only shows if it takes longer than a moment). */
    data object Loading : LibraryState
    data class Ready(val library: MusicLibrary) : LibraryState
}

/**
 * The music library, from whichever source the user chose (see
 * [MusicSourceKind]). Screens collect [state]; it updates by itself when
 * files change.
 *
 *   MusicPrefs.source ─┐
 *   access granted? ───┼─▶ MediaStoreSource / FolderSource ─▶ MusicLibrary ─▶ state
 *
 * Kept warm for 5 s after the last screen stops watching, so hopping between
 * music screens never rescans.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(
    private val context: Context,
    private val prefs: MusicPrefs,
    private val scope: CoroutineScope,
) {
    private val mediaStore = MediaStoreSource(context.contentResolver)
    private val folder = FolderSource(context)

    /** Bumped when the app comes back to the front, to re-check permissions. */
    private val accessChecks = MutableStateFlow(0)

    val state: StateFlow<LibraryState> =
        combine(prefs.source, accessChecks) { choice, _ -> choice }
            .flatMapLatest { choice -> libraryFor(choice) }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), LibraryState.Loading)

    private fun libraryFor(choice: MusicSourceChoice): Flow<LibraryState> = when (choice.kind) {
        MusicSourceKind.Unset -> flowOf(LibraryState.NeedsSource(accessLost = false))
        MusicSourceKind.Files ->
            if (!hasAudioPermission()) {
                flowOf(LibraryState.NeedsSource(accessLost = true))
            } else {
                mediaStore.songs().map { LibraryState.Ready(MusicLibrary.from(it)) }
            }
        MusicSourceKind.Folder -> {
            val uri = choice.folderUri?.let(Uri::parse)
            if (uri == null || !hasFolderAccess(uri)) {
                flowOf(LibraryState.NeedsSource(accessLost = true))
            } else {
                folder.songs(uri).map<List<Song>, LibraryState> { LibraryState.Ready(MusicLibrary.from(it)) }
                    .onStart { emit(LibraryState.Loading) }
            }
        }
    }

    fun hasAudioPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** True while we still hold the long-lived grant Android gave us for the folder. */
    private fun hasFolderAccess(uri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }

    /** Call after the permission dialog closes, or when returning from Android settings. */
    fun recheckAccess() {
        accessChecks.value++
    }

    fun useMusicFiles() {
        scope.launch { prefs.setSource(MusicSourceKind.Files) }
        recheckAccess()
    }

    /**
     * The user picked a folder in the system picker. Ask Android to keep our
     * read access after restarts ("persistable" permission), then save it.
     */
    fun useFolder(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        scope.launch { prefs.setSource(MusicSourceKind.Folder, uri.toString()) }
    }

    /** Back to the first-run choices (settings › music › change source). */
    fun resetSource() {
        scope.launch { prefs.setSource(MusicSourceKind.Unset) }
    }
}
