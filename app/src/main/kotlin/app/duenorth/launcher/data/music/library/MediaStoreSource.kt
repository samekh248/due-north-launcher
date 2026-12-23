package app.duenorth.launcher.data.music.library

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import app.duenorth.launcher.data.music.artwork.ArtworkLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest

/**
 * Reads songs from MediaStore: Android's own index of every media file on the
 * phone. Android keeps it up to date as files arrive, so a query is fast (a
 * database read, no file scanning) and we can watch it for changes.
 *
 * Needs READ_MEDIA_AUDIO; [LibraryRepository] only calls this once granted.
 */
class MediaStoreSource(private val resolver: ContentResolver) {

    /**
     * The songs now, then again whenever files are added, removed or edited.
     * Bursts of changes (copying an album) are coalesced into one rescan.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun songs(): Flow<List<Song>> = changes()
        .mapLatest { change ->
            // The first read is right away: opening music shouldn't wait for a debounce.
            // Later ones wait a moment; mapLatest cancels the wait if another change arrives first.
            if (change == Change.Later) delay(RESCAN_DEBOUNCE_MS)
            query()
        }
        .flowOn(Dispatchers.IO)

    private enum class Change { First, Later }

    /** Emits once at start, then once per change notification. */
    private fun changes(): Flow<Change> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Change.Later)
            }
        }
        resolver.registerContentObserver(COLLECTION, true, observer)
        trySend(Change.First)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.buffer(Channel.CONFLATED)

    private fun query(): List<Song> {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ARTIST,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        // Only music: skips ringtones, notification sounds, voice recordings, podcasts.
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val songs = ArrayList<Song>()
        resolver.query(COLLECTION, projection, selection, null, null)?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ARTIST)
            val albumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val duration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val track = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val year = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val added = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val uri = ContentUris.withAppendedId(COLLECTION, c.getLong(id))
                val artistName = c.getString(artist).cleanTag() ?: UNKNOWN_ARTIST
                // TRACK packs the disc in the thousands: 2005 = disc 2, track 5.
                val trackRaw = c.getInt(track)
                songs += Song(
                    id = uri.toString(),
                    title = c.getString(title).cleanTag() ?: "untitled",
                    artist = artistName,
                    album = c.getString(album).cleanTag() ?: UNKNOWN_ALBUM,
                    albumArtist = c.getString(albumArtist).cleanTag() ?: artistName,
                    durationMs = c.getLong(duration),
                    track = trackRaw % 1000,
                    disc = (trackRaw / 1000).coerceAtLeast(1),
                    year = c.getInt(year),
                    addedAtSec = c.getLong(added),
                    artworkKey = ArtworkLoader.albumKey(c.getLong(albumId)),
                )
            }
        }
        return songs
    }

    private companion object {
        val COLLECTION = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        const val RESCAN_DEBOUNCE_MS = 400L
    }
}

/** MediaStore writes "<unknown>" for missing tags; treat that and blanks as missing. */
internal fun String?.cleanTag(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
