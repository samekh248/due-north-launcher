package app.duenorth.launcher.data.music.playback

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import app.duenorth.launcher.DueNorthApplication
import app.duenorth.launcher.MainActivity
import app.duenorth.launcher.data.music.artwork.ArtworkLoader
import app.duenorth.launcher.data.music.artwork.ArtworkProvider
import app.duenorth.launcher.data.music.library.Song
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * The music player itself lives here, in a Service, not in a screen.
 *
 * (A MediaLibraryService is a MediaSessionService that can also be browsed,
 * which is what Android Auto needs: see LibraryCallback.)
 *
 * Why a Service? An Activity (our UI) can be paused or destroyed whenever you
 * leave it. A Service is how Android lets work continue in the background.
 * Media3's MediaSessionService does the heavy lifting:
 *
 *   ┌─────────────── PlaybackService ───────────────┐
 *   │  ExoPlayer ── decodes + plays the audio       │
 *   │  MediaSession ── publishes "what's playing"   │──▶ lock screen, notification,
 *   │                  and accepts commands         │    headphone buttons, Bluetooth,
 *   └───────────────────────────▲───────────────────┘    car, watch, Quick Settings
 *                               │ MediaController
 *                          MusicPlayer (our UI's side)
 *
 * While music plays, Media3 promotes this to a "foreground service" with the
 * media notification, which is what keeps Android from stopping it.
 * (Manifest: FOREGROUND_SERVICE + FOREGROUND_SERVICE_MEDIA_PLAYBACK.)
 */
@OptIn(UnstableApi::class) // setBitmapLoader is marked "unstable" (its API may still change)
class PlaybackService : MediaLibraryService() {

    private var session: MediaLibrarySession? = null

    /** For the library callback's look-ups. Cancelled with the service. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            // handleAudioFocus = true: pause when a call comes in or another app
            // starts playing, and duck (lower volume) under navigation prompts.
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            // Pause when headphones are unplugged or Bluetooth disconnects.
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(radioFriendlyBuffer())
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(audioOffload())
            .build()
        player.addListener(SkipUnplayable(player))

        // Tapping the notification opens Due North straight on now playing.
        val openNowPlaying = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setAction(ACTION_OPEN_NOW_PLAYING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val container = (application as DueNorthApplication).container
        val artwork = container.artwork
        // A *library* session: besides playing, it can be browsed (Android Auto,
        // watches). The callback serves the library and vets what gets queued.
        session = MediaLibrarySession.Builder(this, player, LibraryCallback(this, container, scope, packageName, ::playableUri))
            .setSessionActivity(openNowPlaying)
            .setBitmapLoader(ArtworkBitmapLoader(artwork, DataSourceBitmapLoader(this)))
            .setMediaButtonPreferences(CarButtons.forPlayer(player))
            .build()
        // Keep the shuffle/repeat buttons (car, notification) showing the
        // current mode, whoever changed it.
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refreshButtons()
            override fun onRepeatModeChanged(repeatMode: Int) = refreshButtons()
        })
        // Have the car's covers ready before Android Auto asks for them.
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = warmCarCovers(player)
            override fun onTimelineChanged(timeline: Timeline, reason: Int) = warmCarCovers(player)
        })
    }

    /**
     * Makes the cover files Android Auto will ask for next: the song playing
     * and the one after it (see ArtworkProvider.warm). Covers already made
     * are a quick "file exists" check, so calling this often is cheap.
     */
    private fun warmCarCovers(player: Player) {
        val next = player.nextMediaItemIndex
        listOfNotNull(
            player.currentMediaItem,
            if (next == C.INDEX_UNSET) null else player.getMediaItemAt(next),
        ).forEach { item ->
            item.mediaMetadata.artworkUri?.let(ArtworkLoader::fromUri)?.let { ArtworkProvider.warm(this, it) }
        }
    }

    /**
     * Where to read a song from:
     *   content://…  a file on the phone (its id already is the address)
     *   plex:…       a downloaded copy if there is one, otherwise a stream
     *                from your Plex server
     */
    private fun playableUri(item: MediaItem): Uri? {
        val id = item.mediaId
        if (id.startsWith("content://")) return Uri.parse(id)
        if (!id.startsWith(Song.PLEX_ID_PREFIX)) return null
        val container = (application as DueNorthApplication).container
        container.plexDownloads.file(id)?.let { return Uri.fromFile(it) }
        val path = container.plex.song(id)?.remotePath
            ?: item.requestMetadata.extras?.getString(MusicPlayer.EXTRA_REMOTE_PATH)
            ?: return null
        return container.plex.streamUrl(path)?.let(Uri::parse)
    }

    private fun refreshButtons() {
        session?.let { it.setMediaButtonPreferences(CarButtons.forPlayer(it.player)) }
    }

    /** Called when a controller (our UI, or the system) wants to connect. */
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /**
     * Audio offload: with the screen off, the phone's audio chip decodes the
     * song by itself and the main processor goes to sleep, waking only to
     * hand over the next chunk. Android's guidance for long listening with
     * the screen off. Used only where the phone supports the file's format
     * *and* can switch songs without a gap, so albums that run together
     * still do. Anything else plays the normal way, automatically.
     */
    private fun audioOffload() = TrackSelectionParameters.AudioOffloadPreferences.Builder()
        .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
        .setIsGaplessSupportRequired(true)
        .build()

    /**
     * How much of a Plex stream to read ahead. The phone's radio (Wi-Fi or
     * mobile) stays awake for a while after every download, so many small
     * top-ups cost far more than a few big ones:
     *
     *   default    ▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮▮  tops up 50 s ahead, little and often
     *   ours       ▮▮▮▮▮      ▮▮▮▮▮       fills to 5 min, sleeps until 2 min left
     *
     * Capped at [BUFFER_BYTES] so a lossless file can't use too much memory.
     * Songs on the phone and downloads read from storage, so this changes
     * little for them.
     */
    private fun radioFriendlyBuffer() = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            BUFFER_MIN_MS,
            BUFFER_MAX_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS, // start playing as soon as before
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
        )
        .setTargetBufferBytes(BUFFER_BYTES)
        .build()

    companion object {
        private const val BUFFER_MIN_MS = 2 * 60_000
        private const val BUFFER_MAX_MS = 5 * 60_000
        private const val BUFFER_BYTES = 32 * 1024 * 1024
        const val ACTION_OPEN_NOW_PLAYING = "app.duenorth.launcher.action.OPEN_NOW_PLAYING"
    }
}

/**
 * A Plex song can't stream with no connection (or a file may have gone).
 * Rather than stopping dead, skip ahead to the next song, which may be a
 * download or on the phone. Gives up after trying every song once.
 */
private class SkipUnplayable(private val player: ExoPlayer) : Player.Listener {
    private var failuresInARow = 0

    override fun onPlayerError(error: PlaybackException) {
        failuresInARow++
        if (failuresInARow < player.mediaItemCount && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
            player.play()
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) failuresInARow = 0
    }
}

/**
 * Gives Media3 our album art for the lock screen and notification. Artwork
 * URIs with our own scheme (see [ArtworkLoader.toUri]) are drawn by
 * [ArtworkLoader]; anything else goes to Media3's standard loader.
 */
@OptIn(UnstableApi::class)
private class ArtworkBitmapLoader(
    private val artwork: ArtworkLoader,
    private val fallback: BitmapLoader,
) : BitmapLoader {
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean = fallback.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = fallback.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val key = ArtworkLoader.fromUri(uri) ?: return fallback.loadBitmap(uri)
        return executor.submit(Callable { artwork.loadBlocking(key, NOTIFICATION_ART_PX) ?: throw IOException("no artwork") })
    }

    private companion object {
        const val NOTIFICATION_ART_PX = 512
    }
}
