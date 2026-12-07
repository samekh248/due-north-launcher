package app.duenorth.launcher.data.status

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import app.duenorth.launcher.data.music.playback.MusicPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What's playing: in Due North's own player, or in whichever music app is active. */
data class NowPlaying(
    val title: String,
    val artist: String?,
    val album: String?,
    val isPlaying: Boolean,
    val packageName: String,
    /** Due North's own player: which cover to load ([app.duenorth.launcher.data.music.artwork.ArtworkLoader]). */
    val artworkKey: String? = null,
    /** Another app's player: the cover it published with the song, if any. */
    val art: Bitmap? = null,
)

/**
 * Reads and controls the current media session: the system's shared "what's
 * playing" API that every music app publishes to (it's what drives the
 * lock-screen player). Works with any app, fully offline.
 *
 * Due North's own player ([MusicPlayer]) is shown first whenever it has a
 * song loaded, unless another app is actually playing and ours isn't.
 * Reading OTHER apps' sessions needs notification access, so those only
 * show while [NotificationStatusRepository.connected] is true.
 *
 * Play/pause is optimistic: the button flips at once, and the real state
 * from the app replaces it a moment later (or the guess is dropped after 2 s
 * if the app never answers).
 *
 * Commands go to whichever player is shown.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingRepository(
    context: Context,
    notificationStatus: NotificationStatusRepository,
    private val ownPlayer: MusicPlayer,
    private val appScope: CoroutineScope,
) {
    private val ownPackage = context.packageName
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = notificationStatus.listenerComponent
    private val mainHandler = Handler(Looper.getMainLooper())

    /** The session we're showing. Only touched on the main thread. */
    private var controller: MediaController? = null

    /** An optimistic play/pause guess, or null when we trust the app's own state. */
    private val pendingPlaying = MutableStateFlow<Boolean?>(null)
    private var pendingTimeout: Job? = null

    private val actual: Flow<NowPlaying?> = notificationStatus.connected
        .flatMapLatest { connected -> if (connected) sessions() else flowOf(null) }
        .onEach { real -> if (real?.isPlaying == pendingPlaying.value) pendingPlaying.value = null }
        .flowOn(Dispatchers.Main.immediate)

    private val otherApps: Flow<NowPlaying?> =
        combine(actual, pendingPlaying) { real, guess -> real?.copy(isPlaying = guess ?: real.isPlaying) }

    val nowPlaying: StateFlow<NowPlaying?> =
        combine(ownPlayer.nowPlaying, otherApps) { own, other ->
            when {
                own != null && (own.isPlaying || other?.isPlaying != true) -> own
                else -> other?.takeIf { it.packageName != ownPackage } ?: own
            }
        }.stateIn(appScope, SharingStarted.WhileSubscribed(5_000), null)

    /** True when [nowPlaying] is Due North's own player (so the full player can show). */
    fun isOwn(playing: NowPlaying?): Boolean = playing?.packageName == ownPackage

    fun togglePlayPause() {
        val current = nowPlaying.value ?: return
        if (isOwn(current)) return ownPlayer.togglePlayPause()
        val controls = controller?.transportControls ?: return
        val target = !current.isPlaying
        pendingPlaying.value = target // optimistic: the UI flips this frame
        if (target) controls.play() else controls.pause()
        pendingTimeout?.cancel()
        pendingTimeout = appScope.launch {
            delay(2_000)
            pendingPlaying.value = null
        }
    }

    fun skipNext() {
        if (isOwn(nowPlaying.value)) return ownPlayer.next()
        controller?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        if (isOwn(nowPlaying.value)) return ownPlayer.previous()
        controller?.transportControls?.skipToPrevious()
    }

    /**
     * Follows the active sessions. Prefers one that's playing; otherwise the
     * most recent (the system lists them newest first).
     */
    private fun sessions(): Flow<NowPlaying?> = callbackFlow {
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) { trySend(controller?.toNowPlaying()) }
            override fun onPlaybackStateChanged(state: PlaybackState?) { trySend(controller?.toNowPlaying()) }
            override fun onSessionDestroyed() {
                controller?.unregisterCallback(this)
                controller = null
                trySend(null)
            }
        }

        fun follow(sessions: List<MediaController>?) {
            val best = sessions.orEmpty().let { list -> list.firstOrNull { it.isPlaying() } ?: list.firstOrNull() }
            if (best?.sessionToken != controller?.sessionToken) {
                controller?.unregisterCallback(callback)
                controller = best
                best?.registerCallback(callback, mainHandler)
            }
            trySend(best?.toNowPlaying())
        }

        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { follow(it) }
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listener, mainHandler)
            follow(sessionManager.getActiveSessions(listener))
        } catch (_: SecurityException) {
            trySend(null) // access was revoked
        }

        awaitClose {
            sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
            controller?.unregisterCallback(callback)
            controller = null
        }
    }
}

private fun MediaController.isPlaying(): Boolean =
    playbackState?.state == PlaybackState.STATE_PLAYING || playbackState?.state == PlaybackState.STATE_BUFFERING

private fun MediaController.toNowPlaying(): NowPlaying? {
    val m = metadata ?: return null
    val title = m.getString(MediaMetadata.METADATA_KEY_TITLE)
        ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        ?: return null
    return NowPlaying(
        title = title,
        artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
        album = m.getString(MediaMetadata.METADATA_KEY_ALBUM),
        isPlaying = isPlaying(),
        packageName = packageName,
        // Apps publish the cover under one of these keys (most use ALBUM_ART).
        art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
    )
}
