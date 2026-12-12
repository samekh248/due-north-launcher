package app.duenorth.launcher.data.music.plex

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.duenorth.launcher.DueNorthApplication
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.online.OnlineHttp
import app.duenorth.launcher.data.storage.JsonFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** The song downloading right now, and how far along it is. */
@Immutable
data class DownloadProgress(val songId: String, val bytes: Long, val totalBytes: Long) {
    /** 0…1, or null while the server hasn't said how big the file is. */
    val fraction: Float? get() = if (totalBytes > 0) (bytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
}

/** Why the queue has stopped for now (it carries on by itself). */
enum class DownloadPause {
    /** Less than [PlexDownloads.MIN_FREE_BYTES] left on the phone. */
    STORAGE_FULL,

    /** The server didn't answer. WorkManager tries again a little later. */
    NO_SERVER,
}

/**
 * Plex songs saved on the phone, so they play with no connection.
 *
 *   "download" ─▶ queue (a list of song ids, saved to disk, any length)
 *                    │
 *                    ▼
 *                 ONE WorkManager job takes songs off the front, one at a time
 *                 (waits for a connection, survives the app closing,
 *                  picks up a half-done song where it stopped)
 *                    │
 *                    ▼
 *                 files/music/downloads/<id>.flac ─▶ the player plays the file
 *                                                    instead of streaming
 *
 * WorkManager is Android's "do this reliably in the background" tool: jobs
 * are saved to disk and run even if Due North is closed or the phone restarts.
 *
 * Why one job for the whole queue, not one per song: a big playlist can be
 * thousands of songs. Thousands of jobs swamp Android's job scheduler (it
 * only schedules a few dozen per app at a time), and the ones that did
 * start all downloaded at once over one connection, so none finished before
 * Android's ten-minute limit per job stopped it, and each started over from
 * zero. Everything sat on "waiting". Now one song downloads at a time at
 * full speed, and a song cut off part-way resumes from where it stopped
 * (an HTTP "Range" request) instead of starting over.
 */
class PlexDownloads(context: Context, private val scope: CoroutineScope) {
    private val dir = File(context.filesDir, "music/downloads")
    private val work = WorkManager.getInstance(context)
    private val savedQueue = JsonFile(File(context.filesDir, "music/plex-download-queue.json"), SavedQueue.serializer())

    /** What survives a restart: songs still to fetch, and songs that couldn't be fetched. */
    @Serializable
    private data class SavedQueue(val waiting: List<String> = emptyList(), val failed: List<String> = emptyList())

    private val _downloaded = MutableStateFlow<Map<String, File>>(emptyMap())
    /** Song id → its file, for every finished download. */
    val downloaded: StateFlow<Map<String, File>> = _downloaded.asStateFlow()

    // Kotlin's Set keeps insertion order, so this is also the queue's order:
    // first() is the song downloading now.
    private val _pending = MutableStateFlow<Set<String>>(emptySet())
    /** Song ids waiting or downloading right now, in queue order. */
    val pending: StateFlow<Set<String>> = _pending.asStateFlow()

    private val _failed = MutableStateFlow<Set<String>>(emptySet())
    /** Songs the server no longer has (deleted or moved). Shown so you can try again or let go. */
    val failed: StateFlow<Set<String>> = _failed.asStateFlow()

    private val _progress = MutableStateFlow<DownloadProgress?>(null)
    val progress: StateFlow<DownloadProgress?> = _progress.asStateFlow()

    private val _paused = MutableStateFlow<DownloadPause?>(null)
    /** Why the queue is stopped for now, or null when it's moving (or empty). */
    val paused: StateFlow<DownloadPause?> = _paused.asStateFlow()

    /** Guards [draining] and the order of queue file writes. */
    private val lock = Mutex()

    /** True while the worker is taking songs off the queue (see [kick]). */
    private var draining = false

    private val loaded = CompletableDeferred<Unit>()

    init {
        scope.launch(Dispatchers.IO) {
            try {
                val found = dir.listFiles().orEmpty()
                    .filter { it.isFile && !it.name.endsWith(".tmp") && !it.name.endsWith(PART) }
                    .associateBy { Song.PLEX_ID_PREFIX + it.nameWithoutExtension }
                _downloaded.update { found + it }
                val saved = savedQueue.read()
                // Saved first, then anything queued in the moments before this finished.
                _pending.update { saved?.waiting.orEmpty().toSet() + it }
                _failed.update { saved?.failed.orEmpty().toSet() + it }
                adoptOldJobs()
            } finally {
                loaded.complete(Unit)
            }
            if (_pending.value.isNotEmpty()) {
                save()
                kick()
            }
        }
    }

    /**
     * Earlier versions queued one job per song. Takes any still waiting into
     * the new queue and clears them out of WorkManager's database.
     */
    private suspend fun adoptOldJobs() {
        val old = runCatching { work.getWorkInfosByTagFlow(OLD_TAG).first() }.getOrDefault(emptyList())
        if (old.isEmpty()) return
        val ids = old.filter { !it.state.isFinished }
            .flatMap { info -> info.tags.filter { it.startsWith(OLD_SONG_TAG) }.map { it.removePrefix(OLD_SONG_TAG) } }
            .filter { it !in _downloaded.value }
        _pending.update { it + ids }
        work.cancelAllWorkByTag(OLD_TAG)
        work.pruneWork() // forget the finished jobs too, so WorkManager's database stays small
    }

    fun file(songId: String): File? = _downloaded.value[songId]?.takeIf { it.exists() }

    /** Queues Plex songs that aren't saved yet. Songs on the phone are skipped. */
    fun download(songs: List<Song>) {
        val ids = songs.filter { it.isPlex && it.id !in _downloaded.value }.map { it.id }
        if (ids.isEmpty()) return
        // Optimistic: the rows say "downloading" this frame; the disk catches up below.
        _pending.update { it + ids }
        _failed.update { it - ids.toSet() }
        scope.launch {
            loaded.await()
            save()
            kick()
        }
    }

    /** Puts songs that couldn't download back in the queue. */
    fun retry(songIds: Collection<String>) {
        val ids = songIds.toSet()
        _failed.update { it - ids }
        _pending.update { it + ids }
        scope.launch {
            loaded.await()
            save()
            kick()
        }
    }

    fun remove(songs: List<Song>) {
        val ids = songs.map { it.id }.toSet()
        cancel(ids)
        val files = _downloaded.value.filterKeys { it in ids }.values
        _downloaded.update { it - ids }
        scope.launch(Dispatchers.IO) { files.forEach(File::delete) }
    }

    /** Stops songs that haven't finished downloading yet (and forgets ones that couldn't). */
    fun cancel(songIds: Collection<String>) {
        val ids = songIds.toSet()
        _pending.update { it - ids }
        _failed.update { it - ids }
        // A song downloading now notices it's gone at its next chunk and moves on.
        scope.launch(Dispatchers.IO) {
            loaded.await()
            save()
            val prefixes = ids.map { fileStem(it) + "." }
            dir.listFiles().orEmpty()
                .filter { f -> f.name.endsWith(PART) && prefixes.any { f.name.startsWith(it) } }
                .forEach(File::delete)
        }
    }

    /** Starts the queue again (offline mode was switched off). */
    fun resume() {
        scope.launch {
            loaded.await()
            if (_pending.value.isNotEmpty()) kick()
        }
    }

    suspend fun removeAll() {
        loaded.await()
        _pending.value = emptySet()
        _failed.value = emptySet()
        _downloaded.value = emptyMap()
        save()
        work.cancelUniqueWork(QUEUE_WORK)
        withContext(Dispatchers.IO) { dir.deleteRecursively() }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { dir.walk().filter { it.isFile }.sumOf { it.length() } }

    // ── The queue job ───────────────────────────────────────────────────────

    /**
     * Makes sure a job is on its way to work through the queue.
     *
     *  - The job is running: nothing to do, it reads the queue again before it stops.
     *  - Otherwise (none, waiting for a connection, or waiting to retry):
     *    REPLACE puts a fresh one in, which starts as soon as there's a connection.
     */
    private suspend fun kick(): Unit = lock.withLock {
        if (draining) return@withLock
        val request = OneTimeWorkRequestBuilder<PlexDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            // After a dropped connection: try again in 30 s, then 60 s, 90 s… (not doubling into hours).
            .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_AFTER_SEC, TimeUnit.SECONDS)
            .addTag(QUEUE_TAG)
            .build()
        work.enqueueUniqueWork(QUEUE_WORK, ExistingWorkPolicy.REPLACE, request)
        Unit
    }

    internal suspend fun awaitLoaded() = loaded.await()

    /** Claims the queue for one job. False if another job already has it. */
    internal suspend fun startDraining(): Boolean = lock.withLock {
        if (draining) return@withLock false
        draining = true
        true
    }

    internal suspend fun stopDraining() = lock.withLock {
        draining = false
        _progress.value = null
    }

    /**
     * The next song to fetch. When the queue is empty, stops draining in the
     * same step, so a song queued a moment later starts a new job (see [kick]).
     */
    internal suspend fun next(): String? = lock.withLock {
        val done = _downloaded.value
        if (_pending.value.any { it in done }) _pending.update { queue -> queue.filterTo(LinkedHashSet()) { it !in done } }
        val id = _pending.value.firstOrNull()
        if (id == null) draining = false
        id
    }

    internal fun isQueued(songId: String): Boolean = songId in _pending.value

    internal fun reportProgress(songId: String, bytes: Long, total: Long) {
        _progress.value = DownloadProgress(songId, bytes, total)
        _paused.value = null
    }

    internal fun pause(reason: DownloadPause?) {
        _paused.value = reason
    }

    internal suspend fun finished(songId: String, file: File) {
        _downloaded.update { it + (songId to file) }
        _pending.update { it - songId }
        save()
    }

    internal suspend fun couldNotDownload(songId: String) {
        _pending.update { it - songId }
        _failed.update { it + songId }
        save()
    }

    /** Is there room for another song, with [MIN_FREE_BYTES] to spare for the rest of the phone? */
    internal fun hasRoom(): Boolean {
        dir.mkdirs()
        return dir.usableSpace > MIN_FREE_BYTES
    }

    private suspend fun save() {
        lock.withLock { savedQueue.write(SavedQueue(_pending.value.toList(), _failed.value.toList())) }
    }

    /** Where a song's file goes: its Plex id, with the original extension (.flac, .mp3…). */
    internal fun target(song: Song): File {
        val ext = song.remotePath.substringAfterLast('/').substringAfterLast('.', "").takeIf { it.length in 1..5 } ?: "audio"
        return File(dir, fileStem(song.id) + "." + ext)
    }

    private fun fileStem(songId: String) = songId.removePrefix(Song.PLEX_ID_PREFIX).filter { it.isLetterOrDigit() }

    companion object {
        /** One job for the whole queue. */
        private const val QUEUE_WORK = "plex-download-queue"
        private const val QUEUE_TAG = "plex-download-queue"

        /** Tags of the old one-job-per-song downloads (see [adoptOldJobs]). */
        private const val OLD_TAG = "plex-download"
        private const val OLD_SONG_TAG = "song:"

        /** A song cut off part-way: <id>.flac.part, resumed next time. */
        internal const val PART = ".part"

        private const val RETRY_AFTER_SEC = 30L

        /** Leave at least this much free, so a huge playlist can't fill the phone. */
        const val MIN_FREE_BYTES = 2L * 1024 * 1024 * 1024
    }
}

/**
 * Works through the download queue, one song at a time. WorkManager starts it
 * on a background thread when there's a connection.
 *
 * Android stops any job after about ten minutes. That's fine here: the song
 * in progress keeps its .part file, WorkManager starts the job again, and it
 * carries on from the same byte.
 */
class PlexDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as DueNorthApplication).container
        val downloads = container.plexDownloads
        val plex = container.plex
        // In a fresh process (the phone restarted, or Android closed the app)
        // the saved queue and Plex account are still being read from disk.
        downloads.awaitLoaded()
        plex.awaitLoaded()
        if (!downloads.startDraining()) return Result.success()
        try {
            while (true) {
                // Offline mode: stop for now. Switching it off starts the queue again (AppContainer).
                if (plex.isOffline) return Result.success()
                val id = downloads.next() ?: return Result.success()
                val song = plex.song(id)
                if (song == null) {
                    // No songs at all: not synced yet or signed out, so try later. Otherwise it's
                    // gone from the server.
                    if (plex.songs.value.isEmpty()) return Result.retry()
                    downloads.couldNotDownload(id)
                    continue
                }
                if (!downloads.hasRoom()) {
                    downloads.pause(DownloadPause.STORAGE_FULL)
                    return Result.retry()
                }
                val url = plex.streamUrl(song)
                if (url == null) {
                    downloads.pause(DownloadPause.NO_SERVER)
                    return Result.retry()
                }
                val target = downloads.target(song)
                try {
                    if (fetchTo(url, target, id, downloads)) downloads.finished(id, target)
                } catch (_: SongGone) {
                    downloads.couldNotDownload(id)
                } catch (_: IOException) {
                    // Connection dropped or the server didn't answer: the .part
                    // file stays, and the retry carries on from there.
                    downloads.pause(DownloadPause.NO_SERVER)
                    return Result.retry()
                }
            }
        } finally {
            // NonCancellable: this must run even when Android stops the job.
            withContext(NonCancellable) { downloads.stopDraining() }
        }
    }

    /**
     * Streams straight to disk (songs can be 50 MB+) into <file>.part, renamed
     * when complete. If a .part is already there, asks the server for only the
     * rest ("Range: bytes=<from>-"); Plex answers 206 with just those bytes.
     *
     * Returns false if the song was cancelled part-way.
     */
    private suspend fun fetchTo(url: String, target: File, songId: String, downloads: PlexDownloads): Boolean =
        withContext(Dispatchers.IO) {
            target.parentFile?.mkdirs()
            val part = File(target.parentFile, target.name + PlexDownloads.PART)
            val have = if (part.exists()) part.length() else 0L
            // The job's own network: the one Android checked "connected" for us.
            val connection = (network?.openConnection(URL(url)) ?: URL(url).openConnection()) as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", OnlineHttp.userAgent)
                if (have > 0) connection.setRequestProperty("Range", "bytes=$have-")
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE) throw SongGone()
                if (code == RANGE_NOT_SATISFIABLE) {
                    part.delete() // the part file doesn't match the server's; start over next try
                    throw IOException("plex $code")
                }
                if (code !in 200..299) throw IOException("plex $code")
                // 206 = "here's the rest"; 200 = the server sent the whole file, so start over.
                val resumed = code == HttpURLConnection.HTTP_PARTIAL
                var bytes = if (resumed) have else 0L
                val total = connection.contentLengthLong.takeIf { it >= 0 }?.let { it + bytes } ?: -1L
                downloads.reportProgress(songId, bytes, total)
                connection.inputStream.use { input ->
                    FileOutputStream(part, resumed).use { output ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        var sinceReport = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            bytes += read
                            sinceReport += read
                            if (sinceReport >= REPORT_EVERY_BYTES) {
                                sinceReport = 0
                                downloads.reportProgress(songId, bytes, total)
                                // Android stopping the job: leave the .part for next time.
                                currentCoroutineContext().ensureActive()
                                if (!downloads.isQueued(songId)) {
                                    output.close()
                                    part.delete()
                                    return@withContext false
                                }
                            }
                        }
                    }
                }
                if (!part.renameTo(target)) throw IOException("couldn't save")
                true
            } finally {
                connection.disconnect()
            }
        }

    /** The server says this song isn't there any more (404). */
    private class SongGone : IOException()

    private companion object {
        const val RANGE_NOT_SATISFIABLE = 416
        const val BUFFER_BYTES = 64 * 1024
        const val REPORT_EVERY_BYTES = 512L * 1024
    }
}
