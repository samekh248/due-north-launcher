package app.duenorth.launcher.data.status

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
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

/** What's playing in whichever music app is active. */
data class NowPlaying(
    val title: String,
    val artist: String?,
    val album: String?,
    val isPlaying: Boolean,
    val packageName: String,
)

/**
 * Reads and controls the current media session: the system's shared "what's
 * playing" API that every music app publishes to (it's what drives the
 * lock-screen player). Works with any app, fully offline.
 *
 * Reading other apps' sessions needs notification access, so this only
 * produces data while [NotificationStatusRepository.connected] is true.
 *
 * Play/pause is optimistic: the button flips at once, and the real state
 * from the app replaces it a moment later (or the guess is dropped after 2 s
 * if the app never answers).
 *
 * The music player proper is step 4; this is the minimum home needs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingRepository(
    context: Context,
    notificationStatus: NotificationStatusRepository,
    private val appScope: CoroutineScope,
) {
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

    val nowPlaying: StateFlow<NowPlaying?> =
        combine(actual, pendingPlaying) { real, guess -> real?.copy(isPlaying = guess ?: real.isPlaying) }
            .stateIn(appScope, SharingStarted.WhileSubscribed(5_000), null)

    fun togglePlayPause() {
        val current = nowPlaying.value ?: return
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
        controller?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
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
    )
}
