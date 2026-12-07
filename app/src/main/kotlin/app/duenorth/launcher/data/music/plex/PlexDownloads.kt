package app.duenorth.launcher.data.music.plex

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.duenorth.launcher.DueNorthApplication
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.online.OnlineHttp
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plex songs saved on the phone, so they play with no connection.
 *
 *   "download" ─▶ WorkManager job per song ─▶ files/music/downloads/<id>.flac
 *                 (waits for a connection,      │
 *                  survives the app closing,    ▼
 *                  retries if it drops)       the player plays the file instead
 *                                             of streaming (PlaybackService)
 *
 * WorkManager is Android's "do this reliably in the background" tool: jobs
 * are saved to disk and run even if Due North is closed or the phone
 * restarts. Each song is its own small job, so no job runs long enough to
 * need a foreground notification (or the permission that goes with one).
 */
class PlexDownloads(context: Context, private val scope: CoroutineScope) {
    private val dir = File(context.filesDir, "music/downloads")
    private val work = WorkManager.getInstance(context)

    private val _downloaded = MutableStateFlow<Map<String, File>>(emptyMap())
    /** Song id → its file, for every finished download. */
    val downloaded: StateFlow<Map<String, File>> = _downloaded.asStateFlow()

    /** Song ids waiting or downloading right now. */
    val pending: StateFlow<Set<String>> = work.getWorkInfosByTagFlow(TAG)
        .map { infos ->
            infos.filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED }
                .flatMap { info -> info.tags.filter { it.startsWith(SONG_TAG) }.map { it.removePrefix(SONG_TAG) } }
                .toSet()
        }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    init {
        scope.launch(Dispatchers.IO) {
            val found = dir.listFiles().orEmpty()
                .filter { it.isFile && !it.name.endsWith(".tmp") }
                .associateBy { Song.PLEX_ID_PREFIX + it.nameWithoutExtension }
            _downloaded.update { found + it }
        }
    }

    fun file(songId: String): File? = _downloaded.value[songId]?.takeIf { it.exists() }

    /** Queues Plex songs that aren't saved yet. Songs on the phone are skipped. */
    fun download(songs: List<Song>) {
        val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        songs.filter { it.isPlex && it.id !in _downloaded.value }.forEach { song ->
            val request = OneTimeWorkRequestBuilder<PlexDownloadWorker>()
                .setInputData(workDataOf(KEY_SONG to song.id))
                .setConstraints(connected)
                .addTag(TAG)
                .addTag(SONG_TAG + song.id)
                .build()
            // KEEP: tapping download twice doesn't fetch twice.
            work.enqueueUniqueWork(UNIQUE + song.id, ExistingWorkPolicy.KEEP, request)
        }
    }

    fun remove(songs: List<Song>) {
        val ids = songs.map { it.id }.toSet()
        ids.forEach { work.cancelUniqueWork(UNIQUE + it) }
        val files = _downloaded.value.filterKeys { it in ids }.values
        _downloaded.update { it - ids }
        scope.launch(Dispatchers.IO) { files.forEach(File::delete) }
    }

    /** Stops songs that haven't finished downloading yet. */
    fun cancel(songIds: Collection<String>) {
        songIds.forEach { work.cancelUniqueWork(UNIQUE + it) }
    }

    suspend fun removeAll() {
        work.cancelAllWorkByTag(TAG)
        _downloaded.value = emptyMap()
        withContext(Dispatchers.IO) { dir.deleteRecursively() }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { dir.walk().filter { it.isFile }.sumOf { it.length() } }

    /** Where a song's file goes: its Plex id, with the original extension (.flac, .mp3…). */
    internal fun target(song: Song): File {
        val ext = song.remotePath.substringAfterLast('/').substringAfterLast('.', "").takeIf { it.length in 1..5 } ?: "audio"
        return File(dir, song.id.removePrefix(Song.PLEX_ID_PREFIX).filter { it.isLetterOrDigit() } + "." + ext)
    }

    internal fun finished(songId: String, file: File) {
        _downloaded.update { it + (songId to file) }
    }

    companion object {
        private const val TAG = "plex-download"
        private const val SONG_TAG = "song:"
        private const val UNIQUE = "plex-download:"
        internal const val KEY_SONG = "song"
    }
}

/** Downloads one song. WorkManager runs it on a background thread when there's a connection. */
class PlexDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as DueNorthApplication).container
        val id = inputData.getString(PlexDownloads.KEY_SONG) ?: return Result.failure()
        val song = container.plex.song(id) ?: return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        val url = container.plex.streamUrl(song) ?: return Result.retry()
        val target = container.plexDownloads.target(song)
        return try {
            fetchTo(url, target)
            container.plexDownloads.finished(id, target)
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    /** Streams straight to disk (songs can be 50 MB+), into a temp file renamed when complete. */
    private suspend fun fetchTo(url: String, target: File) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", OnlineHttp.userAgent)
            if (connection.responseCode !in 200..299) throw IOException("plex ${connection.responseCode}")
            connection.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(target)) throw IOException("couldn't save")
        } finally {
            connection.disconnect()
            tmp.delete()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
