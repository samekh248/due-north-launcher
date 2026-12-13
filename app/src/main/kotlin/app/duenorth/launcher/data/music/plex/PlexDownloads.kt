package app.duenorth.launcher.data.music.plex

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** The song downloading right now, how far along it is, and how fast. */
@Immutable
data class DownloadProgress(val songId: String, val bytes: Long, val totalBytes: Long, val bytesPerSec: Long = 0) {
    /** 0…1, or null while the server hasn't said how big the file is. */
    val fraction: Float? get() = if (totalBytes > 0) (bytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
}

/** What the download queue is doing, in one word. The downloads manager shows it. */
enum class QueueState {
    /** Nothing queued. */
    IDLE,

    /** A song is coming in right now. */
    DOWNLOADING,

    /** Starting up, or between songs. */
    STARTING,

    /** You paused it. */
    PAUSED,

    /** settings › music › plex offline mode is on. */
    OFFLINE_MODE,

    /** No connection (or no wi-fi, with "wi-fi only" on). */
    NO_NETWORK,

    /** Less than [PlexDownloads.MIN_FREE_BYTES] left on the phone. */
    STORAGE_FULL,

    /** Downloads have used all the space settings › music › download space allows. */
    LIMIT_REACHED,

    /** The server didn't answer. It tries again by itself. */
    NO_SERVER,
}

/**
 * Plex songs saved on the phone, so they play with no connection.
 *
 *   "download" ─▶ queue (a list of song ids, saved to disk, any length)
 *                    │
 *                    ▼
 *                 one downloader takes songs off the front, one at a time:
 *                   • right away, inside the app, while Due North is running
 *                   • or a WorkManager job: after a restart, after the
 *                     connection drops, or when Android closed the app
 *                    │
 *                    ▼
 *                 files/music/downloads/<id>.flac ─▶ the player plays the file
 *                                                    instead of streaming
 *
 * WorkManager is Android's "do this reliably in the background" tool: jobs
 * are saved to disk and run even if Due North is closed or the phone restarts.
 * But Android decides by itself *when* a job runs, so on its own it can leave
 * a queue sitting on "waiting". A launcher's process is almost always
 * running, so the queue also starts straight away in the app, and the job is
 * the safety net. Only one of them works the queue at a time ([draining]).
 *
 * One song at a time at full speed, and a song cut off part-way resumes from
 * where it stopped (an HTTP "Range" request) instead of starting over.
 */
class PlexDownloads(
    context: Context,
    private val scope: CoroutineScope,
    private val plex: PlexAccount,
    /** settings › music › download space: the most downloads may use, in bytes (0 = no limit). */
    private val limitBytes: () -> Long = { 0L },
) {
    private val dir = File(context.filesDir, "music/downloads")
    private val work = WorkManager.getInstance(context)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val savedQueue = JsonFile(File(context.filesDir, "music/plex-download-queue.json"), SavedQueue.serializer())

    /** What survives a restart. */
    @Serializable
    private data class SavedQueue(
        val waiting: List<String> = emptyList(),
        val failed: List<String> = emptyList(),
        val pausedByYou: Boolean = false,
        val wifiOnly: Boolean = false,
    )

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

    private val _pausedByYou = MutableStateFlow(false)
    val pausedByYou: StateFlow<Boolean> = _pausedByYou.asStateFlow()

    private val _wifiOnly = MutableStateFlow(false)
    /** Only download on unmetered networks (wi-fi, ethernet), never mobile data. */
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    /** Set by the downloader when it stops for a reason of its own (storage, server, network). */
    private val problem = MutableStateFlow<QueueState?>(null)

    private val _lastError = MutableStateFlow<String?>(null)
    /**
     * What went wrong last time, in a few words ("timed out", "server said 401"),
     * or null. Shown under "can't reach your server" so a stuck queue says why.
     */
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /** Pokes the in-app downloader out of its wait between tries (see [startInApp]). */
    private val wake = Channel<Unit>(Channel.CONFLATED)

    /**
     * Times in a row the server answered with an error for one song. After
     * [MAX_STRIKES] the song moves to "couldn't download" so it can't hold up
     * the rest of the queue.
     */
    private val strikes = HashMap<String, Int>()

    /** Bumped when a downloader starts or stops, so [state] is worked out again. */
    private val drainingTick = MutableStateFlow(0)

    /** What the queue is doing right now, for the downloads manager. */
    val state: StateFlow<QueueState> = combine(
        combine(_pending, _pausedByYou, ::Pair),
        combine(_progress, problem, ::Pair),
        drainingTick,
    ) { (queue, paused), (progress, problem), _ ->
        when {
            queue.isEmpty() -> QueueState.IDLE
            paused -> QueueState.PAUSED
            plex.isOffline -> QueueState.OFFLINE_MODE
            problem != null -> problem
            progress != null -> QueueState.DOWNLOADING
            !hasNetwork() -> QueueState.NO_NETWORK
            else -> QueueState.STARTING
        }
    }.stateIn(scope, SharingStarted.Eagerly, QueueState.IDLE)

    /** Guards [draining] and the order of queue file writes. */
    private val lock = Mutex()

    /** True while a downloader (in the app, or the WorkManager job) is taking songs off the queue. */
    private var draining = false

    /** The in-app downloader, while it runs. */
    @Volatile
    private var inApp: Job? = null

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
                _pausedByYou.value = saved?.pausedByYou == true
                _wifiOnly.value = saved?.wifiOnly == true
                adoptOldJobs()
            } finally {
                loaded.complete(Unit)
            }
            save()
            kick()
            watchdog()
            listenForNetwork()
        }
    }

    /** A connection came back (or changed): try again now instead of waiting out the pause. */
    private fun listenForNetwork() {
        runCatching {
            connectivity?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = tryNow()
            })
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
        runCatching {
            work.cancelAllWorkByTag(OLD_TAG).result.get() // wait (we're on a background thread)
            work.pruneWork() // forget the finished jobs too, so WorkManager's database stays small
        }
    }

    /**
     * A safety net under [kick]: whenever songs are queued but nothing is
     * working on them and no job is waiting to, start again. Catches any
     * moment where a start got lost (the app restarted mid-way, Android
     * cancelled a job).
     */
    private fun watchdog() {
        scope.launch {
            combine(_pending, _pausedByYou, work.getWorkInfosForUniqueWorkFlow(QUEUE_WORK)) { queue, paused, infos ->
                queue.isNotEmpty() && !paused && infos.none { !it.state.isFinished }
            }.collect { stalled -> if (stalled) kick() }
        }
    }

    fun file(songId: String): File? = _downloaded.value[songId]?.takeIf { it.exists() }

    // ── What the screens call ───────────────────────────────────────────────

    /** Queues Plex songs that aren't saved yet. Songs on the phone are skipped. */
    fun download(songs: List<Song>) {
        val ids = songs.filter { it.isPlex && it.id !in _downloaded.value }.map { it.id }
        if (ids.isEmpty()) return
        // Optimistic: the rows say "downloading" this frame; the disk catches up below.
        _pending.update { it + ids }
        _failed.update { it - ids.toSet() }
        saveAndKick()
    }

    /** Puts songs that couldn't download back in the queue. */
    fun retry(songIds: Collection<String>) {
        val ids = songIds.toSet()
        _failed.update { it - ids }
        _pending.update { it + ids }
        saveAndKick()
    }

    /**
     * Moves songs to the front of the queue. The song downloading now keeps
     * going; these come straight after it.
     */
    fun downloadNext(songIds: Collection<String>) {
        val ids = songIds.filter { it in _pending.value }
        if (ids.isEmpty()) return
        _pending.update { queue ->
            val current = _progress.value?.songId?.takeIf { it in queue && it !in ids }
            LinkedHashSet<String>().apply {
                current?.let(::add)
                addAll(ids)
                addAll(queue)
            }
        }
        saveAndKick()
    }

    /** Pauses the whole queue. The song in progress keeps what it has and resumes later. */
    fun pause() {
        _pausedByYou.value = true
        inApp?.cancel()
        scope.launch {
            loaded.await()
            save()
            work.cancelUniqueWork(QUEUE_WORK)
        }
    }

    fun resumeAll() {
        _pausedByYou.value = false
        problem.value = null
        saveAndKick()
    }

    fun setWifiOnly(on: Boolean) {
        _wifiOnly.value = on
        problem.value = null
        // Start over with the new rule: the job's network requirement changes.
        inApp?.cancel()
        scope.launch {
            loaded.await()
            save()
            work.cancelUniqueWork(QUEUE_WORK)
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

    /** Clears the whole queue, and the couldn't-download list. Finished downloads stay. */
    fun cancelAll() = cancel(_pending.value + _failed.value)

    /** Starts the queue again (offline mode was switched off). */
    fun resume() = saveAndKick()

    /** Skips the wait after a failed try and goes again now. */
    fun tryNow() {
        if (_pending.value.isEmpty() || _pausedByYou.value) return
        problem.value = null
        wake.trySend(Unit)
        scope.launch { kick() }
    }

    suspend fun removeAll() {
        loaded.await()
        _pending.value = emptySet()
        _failed.value = emptySet()
        _downloaded.value = emptyMap()
        inApp?.cancel()
        save()
        work.cancelUniqueWork(QUEUE_WORK)
        withContext(Dispatchers.IO) { dir.deleteRecursively() }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { dir.walk().filter { it.isFile }.sumOf { it.length() } }

    // ── Starting the downloader ─────────────────────────────────────────────

    private fun saveAndKick() {
        scope.launch {
            loaded.await()
            save()
            kick()
        }
    }

    /**
     * Gets the queue moving:
     *  1. in the app, right now, if there's a suitable connection
     *  2. and a WorkManager job as the safety net. It starts by itself once
     *     there's a connection (also after a restart), and ends at once if
     *     the app is already on it.
     */
    private suspend fun kick() {
        loaded.await()
        // Offline mode: nothing to do until it's switched off (AppContainer calls resume()).
        if (_pending.value.isEmpty() || _pausedByYou.value || plex.isOffline) return
        if (hasNetwork()) startInApp()
        lock.withLock { if (!draining) enqueueJob(delaySec = 0) }
    }

    /**
     * The in-app downloader. After a failed try while online (server didn't
     * answer) it waits and goes again by itself: 15 s, 30 s, 1 min… up to
     * 5 min, or straight away when you tap "try now". With no usable
     * connection it doesn't count down at all: it waits for the connection
     * to come back. It never depends on Android choosing to run the job.
     */
    private fun startInApp() {
        // Already running (or waiting between tries): leave its pause alone.
        // Only tryNow() cuts a pause short, so nothing can make it hammer the server.
        if (inApp?.isActive == true) return
        inApp = scope.launch(Dispatchers.IO) {
            var waitMs = RETRY_FIRST_MS
            while (isActive) {
                if (!startDraining()) return@launch // the job is on it
                val outcome = try {
                    drain(network = null) { false }
                } finally {
                    withContext(NonCancellable) { stopDraining() }
                }
                if (outcome == Outcome.DONE) return@launch
                // Backup in case Android closes the app meanwhile.
                lock.withLock { if (!draining) enqueueJob(delaySec = RETRY_AFTER_SEC) }
                while (wake.tryReceive().isSuccess) Unit // forget pokes from before this try
                if (hasNetwork()) {
                    // Online but it failed (server asleep, a blip): wait, then try again.
                    withTimeoutOrNull(waitMs) { wake.receive() }
                } else {
                    // No usable connection: a timed retry would only fail again, and
                    // each one wakes the phone. Sleep until the connection comes back
                    // (listenForNetwork pokes us) or you tap "try now". The
                    // WorkManager job queued above is the backup if the app closes.
                    wake.receive()
                }
                delay(MIN_GAP_MS) // even when poked: never two tries within a few seconds
                waitMs = (waitMs * 2).coerceAtMost(RETRY_MAX_MS)
            }
        }
    }

    private fun enqueueJob(delaySec: Long) {
        val network = if (_wifiOnly.value) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = OneTimeWorkRequestBuilder<PlexDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setInitialDelay(delaySec, TimeUnit.SECONDS)
            // After a dropped connection: try again in 30 s, then 60 s, 90 s… (not doubling into hours).
            .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_AFTER_SEC, TimeUnit.SECONDS)
            .addTag(QUEUE_TAG)
            .build()
        // KEEP: a job already waiting (with its own backoff) stays as it is.
        work.enqueueUniqueWork(QUEUE_WORK, ExistingWorkPolicy.KEEP, request)
    }

    /** Is there a connection we may download on (respecting "wi-fi only")? */
    private fun hasNetwork(): Boolean = runCatching {
        val cm = connectivity ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (!_wifiOnly.value || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
    }.getOrDefault(true) // can't tell: try, and let a failed request say so

    // ── The downloader (shared by the app and the job) ──────────────────────

    internal enum class Outcome { DONE, TRY_LATER }

    internal suspend fun awaitLoaded() = loaded.await()

    /** Claims the queue for one downloader. False if another already has it. */
    internal suspend fun startDraining(): Boolean = lock.withLock {
        if (draining) return@withLock false
        draining = true
        drainingTick.update { it + 1 }
        true
    }

    internal suspend fun stopDraining() = lock.withLock {
        draining = false
        _progress.value = null
        drainingTick.update { it + 1 }
    }

    /**
     * Downloads songs from the front of the queue until it's empty, paused,
     * or something stops it.
     *
     * @param network the network to use (the job's own), or null for the default
     * @param stopped true once Android wants the job to stop
     */
    internal suspend fun drain(network: Network?, stopped: () -> Boolean): Outcome {
        plex.awaitLoaded()
        while (!stopped()) {
            if (_pausedByYou.value || plex.isOffline) return Outcome.DONE // resumeAll() / resume() start it again
            val id = next() ?: return Outcome.DONE
            val song = plex.song(id)
            if (song == null) {
                // No songs at all: not synced yet or signed out, so try later.
                // Otherwise it's gone from the server.
                if (plex.songs.value.isEmpty()) {
                    _lastError.value = "plex library not loaded yet"
                    return trouble(QueueState.NO_SERVER)
                }
                couldNotDownload(id)
                continue
            }
            if (!hasRoom()) return trouble(QueueState.STORAGE_FULL)
            if (overLimit()) return trouble(QueueState.LIMIT_REACHED)
            val url = plex.streamUrl(song) ?: run {
                _lastError.value = "no server address yet"
                return trouble(QueueState.NO_SERVER)
            }
            val target = target(song)
            try {
                if (fetchTo(url, target, id, network)) finished(id, target)
                strikes.remove(id)
                _lastError.value = null
            } catch (_: SongGone) {
                couldNotDownload(id)
            } catch (e: ServerSaid) {
                Log.w(TAG, "plex answered ${e.code} for $id")
                _lastError.value = "server said ${e.code}" + if (e.code >= 500) " (busy or down)" else ""
                // 5xx (503 "busy"…) is the server's trouble, not this song's:
                // back off and try later, without counting it against the song.
                if (e.code >= 500) return trouble(QueueState.NO_SERVER)
                // 4xx for this one song: after a few tries, set it aside.
                val count = (strikes[id] ?: 0) + 1
                strikes[id] = count
                if (count < MAX_STRIKES) return trouble(QueueState.NO_SERVER)
                strikes.remove(id)
                couldNotDownload(id) // and carry on with the next song
            } catch (e: IOException) {
                // Connection dropped or the server didn't answer: the .part
                // file stays, and the next try carries on from there.
                Log.w(TAG, "download of $id failed", e)
                _lastError.value = describe(e)
                return trouble(if (hasNetwork()) QueueState.NO_SERVER else QueueState.NO_NETWORK)
            }
        }
        return Outcome.TRY_LATER
    }

    private fun trouble(state: QueueState): Outcome {
        problem.value = state
        return Outcome.TRY_LATER
    }

    /** The next song to fetch, dropping any already saved. */
    private suspend fun next(): String? = lock.withLock {
        val done = _downloaded.value
        if (_pending.value.any { it in done }) _pending.update { queue -> queue.filterTo(LinkedHashSet()) { it !in done } }
        _pending.value.firstOrNull()
    }

    private suspend fun finished(songId: String, file: File) {
        _downloaded.update { it + (songId to file) }
        _pending.update { it - songId }
        save()
    }

    private suspend fun couldNotDownload(songId: String) {
        _pending.update { it - songId }
        _failed.update { it + songId }
        save()
    }

    /**
     * Have downloads used up the space you allowed them? Measured before each
     * song, so the last one may go a little over (songs aren't split).
     */
    private fun overLimit(): Boolean {
        val limit = limitBytes()
        return limit > 0 && dir.walk().filter { it.isFile }.sumOf { it.length() } >= limit
    }

    /** Is there room for another song, with [MIN_FREE_BYTES] to spare for the rest of the phone? */
    private fun hasRoom(): Boolean {
        dir.mkdirs()
        return dir.usableSpace > MIN_FREE_BYTES
    }

    /**
     * Streams straight to disk (songs can be 50 MB+) into <file>.part, renamed
     * when complete. If a .part is already there, asks the server for only the
     * rest ("Range: bytes=<from>-"); Plex answers 206 with just those bytes.
     *
     * Returns false if it stopped part-way: the song was cancelled (its .part
     * is deleted) or the queue was paused (the .part stays for later).
     */
    private suspend fun fetchTo(url: String, target: File, songId: String, network: Network?): Boolean = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, target.name + PART)
        val have = if (part.exists()) part.length() else 0L
        val connection = (network?.openConnection(URL(url)) ?: URL(url).openConnection()) as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("User-Agent", OnlineHttp.userAgent)
            if (have > 0) connection.setRequestProperty("Range", "bytes=$have-")
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE) throw SongGone()
            if (code == RANGE_NOT_SATISFIABLE) {
                part.delete() // the part file doesn't match the server's; start over next try
                throw ServerSaid(code)
            }
            if (code !in 200..299) throw ServerSaid(code)
            problem.value = null
            // 206 = "here's the rest"; 200 = the server sent the whole file, so start over.
            val resumed = code == HttpURLConnection.HTTP_PARTIAL
            var bytes = if (resumed) have else 0L
            val total = connection.contentLengthLong.takeIf { it >= 0 }?.let { it + bytes } ?: -1L
            val speed = Speedometer()
            _progress.value = DownloadProgress(songId, bytes, total)
            var cancelled = false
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
                            _progress.value = DownloadProgress(songId, bytes, total, speed.add(sinceReport))
                            sinceReport = 0
                            // Android stopping the job: leave the .part for next time.
                            currentCoroutineContext().ensureActive()
                            if (_pausedByYou.value) return@withContext false
                            if (songId !in _pending.value) {
                                cancelled = true
                                break
                            }
                        }
                    }
                }
            }
            if (cancelled) {
                part.delete()
                return@withContext false
            }
            if (!part.renameTo(target)) throw IOException("couldn't save the file")
            true
        } finally {
            connection.disconnect()
        }
    }

    /** Bytes per second, smoothed so the number doesn't flicker. */
    private class Speedometer {
        private var last = System.nanoTime()
        private var rate = 0.0

        fun add(bytes: Long): Long {
            val now = System.nanoTime()
            val seconds = (now - last) / 1e9
            last = now
            if (seconds > 0) {
                val sample = bytes / seconds
                rate = if (rate == 0.0) sample else rate * 0.8 + sample * 0.2
            }
            return rate.toLong()
        }
    }

    /** The server says this song isn't there any more (404). */
    private class SongGone : IOException()

    /** The server answered, with an error status (401, 500…). */
    private class ServerSaid(val code: Int) : IOException("server said $code")

    /** A few words for what went wrong, for the downloads manager. */
    private fun describe(e: IOException): String = when (e) {
        is java.net.SocketTimeoutException -> "timed out"
        is java.net.UnknownHostException -> "couldn't find the server's address"
        is java.net.ConnectException -> "connection refused"
        is javax.net.ssl.SSLException -> "secure connection failed"
        else -> e.message?.lowercase()?.take(60) ?: e.javaClass.simpleName.lowercase()
    }

    private suspend fun save() {
        lock.withLock {
            savedQueue.write(SavedQueue(_pending.value.toList(), _failed.value.toList(), _pausedByYou.value, _wifiOnly.value))
        }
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
        private const val PART = ".part"

        private const val TAG = "PlexDownloads"
        private const val RETRY_AFTER_SEC = 30L
        private const val RETRY_FIRST_MS = 15_000L
        private const val RETRY_MAX_MS = 5 * 60_000L
        private const val MAX_STRIKES = 3
        private const val MIN_GAP_MS = 5_000L
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val RANGE_NOT_SATISFIABLE = 416
        private const val BUFFER_BYTES = 64 * 1024
        private const val REPORT_EVERY_BYTES = 256L * 1024

        /** Leave at least this much free, so a huge playlist can't fill the phone. */
        const val MIN_FREE_BYTES = 2L * 1024 * 1024 * 1024
    }
}

/**
 * The safety net for the download queue: WorkManager starts it when there's
 * a connection, even if Due North was closed. If the app is already working
 * the queue, it finds nothing to do and ends.
 *
 * Android stops any job after about ten minutes. That's fine: the song in
 * progress keeps its .part file, WorkManager starts the job again, and it
 * carries on from the same byte.
 */
class PlexDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val downloads = (applicationContext as DueNorthApplication).container.plexDownloads
        // In a fresh process the saved queue is still being read from disk.
        downloads.awaitLoaded()
        if (!downloads.startDraining()) return Result.success() // the app is on it
        return try {
            // The job's own network: the one Android checked "connected" for us.
            when (downloads.drain(network) { isStopped }) {
                PlexDownloads.Outcome.DONE -> Result.success()
                PlexDownloads.Outcome.TRY_LATER -> Result.retry()
            }
        } finally {
            // NonCancellable: this must run even when Android stops the job.
            withContext(NonCancellable) { downloads.stopDraining() }
        }
    }
}
