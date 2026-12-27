package app.duenorth.launcher.data.music.playback

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.duenorth.launcher.data.music.artwork.ArtworkLoader
import app.duenorth.launcher.data.music.library.PlayHistory
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.UNKNOWN_ALBUM
import app.duenorth.launcher.data.music.library.UNKNOWN_ARTIST
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
enum class RepeatMode { Off, All, One }

/** One song waiting in the queue, with its position in the player's list. */
@Immutable
data class QueueEntry(val song: Song, val index: Int)

/**
 * Everything the player screens draw. One immutable snapshot, replaced on
 * every change, so Compose can skip redrawing whatever didn't change.
 */
@Immutable
data class PlayerState(
    val current: Song? = null,
    /** What the play button shows: the user's intent, flipped the instant they tap. */
    val playWhenReady: Boolean = false,
    /** Actually producing sound right now (false while buffering or paused). */
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    /** When [positionMs] was read (SystemClock.elapsedRealtime), so the UI can extrapolate. */
    val sampledAtMs: Long = 0,
    val durationMs: Long = 0,
    val upNext: List<QueueEntry> = emptyList(),
    /**
     * The songs either side of this one, for now playing's cover (swipe it to skip). In play
     * order, and with repeat on they wrap round (after the last comes the first).
     * null = nothing on that side.
     */
    val previous: Song? = null,
    val next: Song? = null,
    val queueSize: Int = 0,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
    /** Set when the current song couldn't play (e.g. a Plex song with no connection). */
    val problem: String? = null,
) {
    /** "2 of 12": how far through the queue we are. */
    val queuePosition: Int get() = (queueSize - upNext.size).coerceAtLeast(1)

    /**
     * The position right now, worked out from the last reading instead of
     * asking the player 60 times a second: last position + time since.
     */
    fun livePositionMs(nowMs: Long = SystemClock.elapsedRealtime()): Long {
        val live = if (isPlaying) positionMs + (nowMs - sampledAtMs) else positionMs
        return if (durationMs > 0) live.coerceIn(0, durationMs) else live.coerceAtLeast(0)
    }
}

/**
 * Our UI's handle on the player running in [PlaybackService].
 *
 * It talks to the service through a Media3 MediaController. A neat property
 * of MediaController: it applies every command to its own copy of the state
 * immediately ("masking"), then reconciles with the real player. So pause,
 * skip and seek are optimistic for free: the UI updates this frame, without
 * waiting for the service to answer.
 *
 * Commands issued before the controller has connected (a few ms after
 * start) are queued and run as soon as it's ready.
 *
 * All calls must happen on the main thread (MediaController's rule).
 */
class MusicPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: QueueStore,
    private val history: PlayHistory,
) {
    private var controller: MediaController? = null
    private var connecting: ListenableFuture<MediaController>? = null
    private val waiting = ArrayList<(MediaController) -> Unit>()

    /** The metadata for every song we've handed to the player, by id. */
    private val songs = HashMap<String, Song>()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** The song we last counted as played, so pausing and resuming doesn't count twice. */
    private var countedId: String? = null

    /**
     * Saves are funnelled through here so a burst of changes writes once.
     * null means "the queue is empty: delete the file". It goes through the
     * same line as the saves, so a save still in flight can't land after the
     * delete and bring an emptied queue back on the next start.
     */
    private val saves = Channel<SavedQueue?>(Channel.CONFLATED)

    init {
        scope.launch { saves.receiveAsFlow().collect { if (it == null) store.clear() else store.save(it) } }
        // Something was playing last time: reconnect so it's ready to resume.
        if (store.exists()) scope.launch(Dispatchers.Main) { connect() }
    }

    /** Due North's own playback, in the shape the home screen's status line understands. */
    val nowPlaying = state
        .map { s ->
            s.current?.let {
                app.duenorth.launcher.data.status.NowPlaying(
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    isPlaying = s.playWhenReady,
                    packageName = context.packageName,
                    artworkKey = it.artworkKey,
                )
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    // ── Commands ────────────────────────────────────────────────────────────

    /** Replace the queue with [list] and play from [startIndex] (or a random song, shuffled). */
    fun play(list: List<Song>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        remember(list)
        withController { c ->
            c.shuffleModeEnabled = shuffle
            val start = if (shuffle) list.indices.random() else startIndex.coerceIn(list.indices)
            c.setMediaItems(list.map(::toMediaItem), start, 0L)
            c.prepare()
            c.play()
        }
    }

    fun togglePlayPause() = withController { c ->
        if (c.playWhenReady) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare() // restored queue: load the file first
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition(0)
            c.play()
        }
    }

    fun next() = withController { it.seekToNextMediaItem() }

    /** Restarts the song if you're more than 3 s in, otherwise goes to the previous one. */
    fun previous() = withController { it.seekToPrevious() }

    /** Always goes to the previous song: swiping, you've already pulled its cover into view. */
    fun previousSong() = withController { it.seekToPreviousMediaItem() }

    /**
     * Names the queue position as well as the time. A plain seekTo(ms) is ignored until the
     * song has loaded (the player doesn't know yet that it can seek in it), and after a
     * restart nothing loads until you press play. See [restore].
     */
    fun seekTo(positionMs: Long) = withController { it.seekTo(it.currentMediaItemIndex, positionMs) }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    /** off → all → one → off. */
    fun cycleRepeat() = withController { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Adds songs to the end of the queue; starts playing if nothing was queued. */
    fun addToQueue(list: List<Song>) {
        if (list.isEmpty()) return
        remember(list)
        withController { c ->
            if (c.mediaItemCount == 0) {
                c.setMediaItems(list.map(::toMediaItem))
                c.prepare()
                c.play()
            } else {
                c.addMediaItems(list.map(::toMediaItem))
            }
        }
    }

    /**
     * Puts songs right after the current one. (With shuffle on, Media3 slots
     * new songs into the shuffle order at random, so "next" is a best effort
     * there; with shuffle off it's exact.)
     */
    fun playNext(list: List<Song>) {
        if (list.isEmpty()) return
        remember(list)
        withController { c ->
            if (c.mediaItemCount == 0) {
                c.setMediaItems(list.map(::toMediaItem))
                c.prepare()
                c.play()
            } else {
                c.addMediaItems(c.currentMediaItemIndex + 1, list.map(::toMediaItem))
            }
        }
    }

    /** Plays a song that's already in the queue. */
    fun jumpTo(index: Int) = withController { c ->
        c.seekToDefaultPosition(index)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun removeFromQueue(index: Int) = withController { it.removeMediaItem(index) }

    fun moveInQueue(from: Int, to: Int) = withController { it.moveMediaItem(from, to) }

    /** Drops everything after the current song. */
    fun clearUpNext() = withController { c ->
        val after = c.currentMediaItemIndex + 1
        if (after < c.mediaItemCount) c.removeMediaItems(after, c.mediaItemCount)
    }

    // ── Connection ──────────────────────────────────────────────────────────

    /**
     * Binds to [PlaybackService] (starting it if needed). Safe to call repeatedly.
     *
     *   buildAsync ─▶ connected ─▶ restore last queue ─▶ ready: run waiting commands
     *                                 (file read)
     *
     * The controller only counts as ready once the saved queue is back, so a
     * command sent in the meantime waits for it. Before, "play" pressed in
     * that moment reached an empty player and did nothing.
     */
    fun connect() {
        if (controller != null || connecting != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                // The service went away (Android stopped it, or it crashed). Forget this
                // controller, or every later command would go to a dead connection and do
                // nothing. The next command reconnects and restores the saved queue.
                override fun onDisconnected(controller: MediaController) {
                    if (this@MusicPlayer.controller !== controller) return
                    this@MusicPlayer.controller = null
                    upNextCache = null
                    _state.value = _state.value.copy(playWhenReady = false, isPlaying = false)
                }
            })
            .buildAsync()
        connecting = future
        future.addListener(
            {
                val c = runCatching { future.get() }.getOrNull()
                if (c == null) {
                    connecting = null
                    return@addListener
                }
                scope.launch(Dispatchers.Main.immediate) {
                    if (c.mediaItemCount == 0) restore(c)
                    connecting = null
                    controller = c
                    c.addListener(listener)
                    publish(c)
                    waiting.forEach { it(c) }
                    waiting.clear()
                }
            },
            context.mainExecutor,
        )
    }

    /**
     * Runs [action] now if connected (else as soon as we are), then publishes
     * the controller's already-updated ("masked") state straight away, so the
     * UI reflects the command this frame.
     */
    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) {
            action(c)
            publish(c)
        } else {
            waiting += { connected -> action(connected); publish(connected) }
            connect()
        }
    }

    /** Puts the last saved queue back into an empty player. Runs on the main thread. */
    private suspend fun restore(c: MediaController) {
        val saved = store.load()
        if (saved != null && saved.songs.isNotEmpty() && c.mediaItemCount == 0) {
            remember(saved.songs)
            c.setMediaItems(saved.songs.map(::toMediaItem), saved.index.coerceIn(saved.songs.indices), saved.positionMs)
            c.shuffleModeEnabled = saved.shuffle
            c.repeatMode = saved.repeat.toPlayer()
            // Not prepared on purpose: nothing loads until you press play.
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val c = controller ?: return
            publish(c)
            countPlay(c, events)
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                )
            ) {
                save(c)
            }
        }
    }

    /**
     * A song counts as played once it actually starts making sound. A new
     * song (or the same one again, on repeat) resets the count guard.
     */
    private fun countPlay(c: MediaController, events: Player.Events) {
        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) countedId = null
        val id = c.currentMediaItem?.mediaId ?: return
        if (c.isPlaying && id != countedId) {
            countedId = id
            history.record(id)
        }
    }

    /** Reads the controller into a fresh [PlayerState]. */
    private fun publish(c: MediaController) {
        val timeline = c.currentTimeline
        if (timeline.isEmpty) {
            _state.value = PlayerState()
            return
        }
        val current = c.currentMediaItem?.let(::songFor)
        _state.value = PlayerState(
            current = current,
            playWhenReady = c.playWhenReady,
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition,
            sampledAtMs = SystemClock.elapsedRealtime(),
            durationMs = c.duration.takeIf { it != C.TIME_UNSET } ?: current?.durationMs ?: 0,
            upNext = upNext(c, timeline),
            previous = neighbour(c, c.previousMediaItemIndex),
            next = neighbour(c, c.nextMediaItemIndex),
            queueSize = c.mediaItemCount,
            shuffle = c.shuffleModeEnabled,
            repeat = when (c.repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.All
                Player.REPEAT_MODE_ONE -> RepeatMode.One
                else -> RepeatMode.Off
            },
            problem = c.playerError?.let { "can't play this one right now" },
        )
    }

    /** The song at [index], or null if there's none there (or it's the current one, on repeat). */
    private fun neighbour(c: MediaController, index: Int): Song? =
        if (index == C.INDEX_UNSET || index == c.currentMediaItemIndex) null else songFor(c.getMediaItemAt(index))

    /**
     * The songs after the current one, in PLAY order (which differs from
     * list order when shuffled). Up to 300 of them, so it's worth not
     * rebuilding on every play/pause: the list is reused until the queue,
     * the current song or shuffle actually changes. (Media3 hands out a new
     * Timeline object whenever the queue changes, so "same object" means
     * "same queue".)
     */
    private fun upNext(c: MediaController, timeline: Timeline): List<QueueEntry> {
        val key = UpNextKey(timeline, c.currentMediaItemIndex, c.shuffleModeEnabled)
        upNextCache?.let { (cachedKey, list) -> if (cachedKey == key) return list }
        val list = ArrayList<QueueEntry>()
        var i = key.index
        while (list.size < MAX_UP_NEXT) {
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, key.shuffle)
            if (i == C.INDEX_UNSET) break
            list += QueueEntry(songFor(c.getMediaItemAt(i)), i)
        }
        upNextCache = key to list
        return list
    }

    /** What [upNext] depends on. The timeline is compared by identity (see above). */
    private class UpNextKey(val timeline: Timeline, val index: Int, val shuffle: Boolean) {
        override fun equals(other: Any?) =
            other is UpNextKey && other.timeline === timeline && other.index == index && other.shuffle == shuffle
        override fun hashCode() = System.identityHashCode(timeline) * 31 + index * 2 + if (shuffle) 1 else 0
    }

    private var upNextCache: Pair<UpNextKey, List<QueueEntry>>? = null

    private fun save(c: MediaController) {
        val queue = (0 until c.mediaItemCount).map { songFor(c.getMediaItemAt(it)) }
        if (queue.isEmpty()) {
            saves.trySend(null) // delete the file, in line with any save before it
            return
        }
        saves.trySend(
            SavedQueue(
                songs = queue,
                index = c.currentMediaItemIndex,
                positionMs = c.currentPosition,
                shuffle = c.shuffleModeEnabled,
                repeat = _state.value.repeat,
            ),
        )
    }

    private fun remember(list: List<Song>) {
        list.forEach { songs[it.id] = it }
    }

    /** Our Song for a player item; rebuilt from its metadata if we've never seen it. */
    private fun songFor(item: MediaItem): Song = songs[item.mediaId] ?: item.mediaMetadata.let { m ->
        Song(
            id = item.mediaId,
            title = m.title?.toString() ?: "untitled",
            artist = m.artist?.toString() ?: UNKNOWN_ARTIST,
            album = m.albumTitle?.toString() ?: UNKNOWN_ALBUM,
            albumArtist = m.albumArtist?.toString() ?: m.artist?.toString() ?: UNKNOWN_ARTIST,
            durationMs = 0,
            artworkKey = m.artworkUri?.let(ArtworkLoader::fromUri) ?: "",
            remotePath = item.requestMetadata.extras?.getString(EXTRA_REMOTE_PATH).orEmpty(),
        )
    }

    companion object {
        /** The queue screen shows at most this many upcoming songs. */
        private const val MAX_UP_NEXT = 300

        /** Key for a Plex song's server path inside a MediaItem's request extras. */
        const val EXTRA_REMOTE_PATH = "app.duenorth.remotePath"
    }
}

/** A Song as a Media3 item. The id is the file's URI (or "plex:…"); the service turns it back into one. */
internal fun toMediaItem(song: Song): MediaItem =
    MediaItem.Builder()
        .setMediaId(song.id)
        // Plex songs carry their server path along, in case the service hasn't loaded the Plex library yet.
        .apply {
            if (song.remotePath.isNotEmpty()) {
                setRequestMetadata(
                    MediaItem.RequestMetadata.Builder()
                        .setExtras(android.os.Bundle().apply { putString(MusicPlayer.EXTRA_REMOTE_PATH, song.remotePath) })
                        .build(),
                )
            }
        }
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                .setAlbumArtist(song.albumArtist)
                .setArtworkUri(song.artworkKey.takeIf { it.isNotEmpty() }?.let(ArtworkLoader::toUri))
                .build(),
        )
        .build()

private fun RepeatMode.toPlayer(): Int = when (this) {
    RepeatMode.Off -> Player.REPEAT_MODE_OFF
    RepeatMode.All -> Player.REPEAT_MODE_ALL
    RepeatMode.One -> Player.REPEAT_MODE_ONE
}
