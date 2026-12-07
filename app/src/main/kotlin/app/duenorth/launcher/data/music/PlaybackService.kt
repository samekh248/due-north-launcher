package app.duenorth.launcher.data.music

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
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.duenorth.launcher.DueNorthApplication
import app.duenorth.launcher.MainActivity
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * The music player itself lives here, in a Service, not in a screen.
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
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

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
            .build()
        player.addListener(SkipUnplayable(player))

        // Tapping the notification opens Due North straight on now playing.
        val openNowPlaying = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setAction(ACTION_OPEN_NOW_PLAYING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val artwork = (application as DueNorthApplication).container.artwork
        session = MediaSession.Builder(this, player)
            .setCallback(SessionCallback(ownPackage = packageName, resolve = ::playableUri))
            .setSessionActivity(openNowPlaying)
            .setBitmapLoader(ArtworkBitmapLoader(artwork, DataSourceBitmapLoader(this)))
            .build()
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

    /** Called when a controller (our UI, or the system) wants to connect. */
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /**
     * Songs arrive from controllers as ids only (Media3 strips file locations
     * for safety when items cross from a controller to the session), and
     * [resolve] turns each id back into something ExoPlayer can read.
     *
     * Only Due North itself may add songs. Other apps (the system UI, a watch)
     * can still play, pause and skip, but can't make us open arbitrary files.
     */
    private class SessionCallback(
        private val ownPackage: String,
        private val resolve: (MediaItem) -> Uri?,
    ) : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            if (controller.packageName != ownPackage) return Futures.immediateFuture(mutableListOf())
            val playable = mediaItems
                .mapNotNull { item -> resolve(item)?.let { item.buildUpon().setUri(it).build() } }
                .toMutableList()
            return Futures.immediateFuture(playable)
        }
    }

    companion object {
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
