package app.duenorth.launcher.data.music.library

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import app.duenorth.launcher.data.music.artwork.ArtworkLoader
import app.duenorth.launcher.data.music.plex.PlexAccount
import app.duenorth.launcher.data.music.plex.PlexDownloads
import app.duenorth.launcher.data.music.plex.PlexState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
 *   access granted? ───┴─▶ MediaStoreSource ─┐
 *   signed in to Plex? ───▶ PlexAccount.songs ─┴─▶ MusicLibrary ─▶ state
 *
 * Songs on the phone and on Plex sit side by side in one library. When the
 * same song is in both, the phone's copy wins (it plays offline).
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
    private val plex: PlexAccount,
    private val downloads: PlexDownloads,
    /** settings › music › plex offline mode. */
    private val plexOffline: Flow<Boolean>,
) {
    private val mediaStore = MediaStoreSource(context.contentResolver)

    /** Bumped when the app comes back to the front, to re-check permissions. */
    private val accessChecks = MutableStateFlow(0)

    private val plexOn = plex.state.map { it is PlexState.SignedIn }.distinctUntilChanged()

    val state: StateFlow<LibraryState> =
        combine(prefs.source, accessChecks, plexOn) { choice, _, plexSignedIn -> choice to plexSignedIn }
            .flatMapLatest { (choice, plexSignedIn) -> libraryFor(choice, plexSignedIn) }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), LibraryState.Loading)

    private fun libraryFor(choice: MusicSourceKind, plexSignedIn: Boolean): Flow<LibraryState> {
        val local: Flow<List<Song>>? = if (choice == MusicSourceKind.Files && hasAudioPermission()) mediaStore.songs() else null
        if (local == null && !plexSignedIn) {
            return flowOf(LibraryState.NeedsSource(accessLost = choice == MusicSourceKind.Files))
        }
        // Offline mode: only the Plex songs saved on the phone.
        val remote = if (!plexSignedIn) {
            flowOf(emptyList())
        } else {
            combine(plex.songs, downloads.downloaded, plexOffline.distinctUntilChanged()) { songs, saved, offline ->
                if (offline) songs.filter { it.id in saved } else songs
            }
                // A finished download changes `saved`, but online the song list is the
                // same: skip it, so the whole library isn't rebuilt for nothing.
                .distinctUntilChanged()
        }
        return combine(local ?: flowOf(emptyList()), remote) { phone, server ->
            val library = MusicLibrary.from(merge(phone, server))
            // Tell the art loader each album's names, for online cover look-ups.
            artwork.albumNames = library.albums.associate { it.artworkKey to ArtworkLoader.AlbumNames(it.artist, it.title) }
            LibraryState.Ready(library)
        }
    }

    /** Phone songs plus the Plex songs that aren't already on the phone. */
    private fun merge(phone: List<Song>, server: List<Song>): List<Song> {
        if (server.isEmpty()) return phone
        fun key(s: Song) = "${s.title.lowercase()}\u0000${s.artist.lowercase()}\u0000${s.album.lowercase()}"
        val onPhone = phone.mapTo(HashSet(), ::key)
        return phone + server.filterNot { key(it) in onPhone }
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
