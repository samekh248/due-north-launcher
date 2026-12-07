package app.duenorth.launcher.data.storage

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * One shared JSON setup: tolerant of fields added or removed in later
 * versions, so an older file still reads after an update.
 */
private val StorageJson = Json { ignoreUnknownKeys = true }

/**
 * A value kept as one small JSON file in the app's private storage (other
 * apps can't read it). Writes go to a temp file that is then renamed over
 * the old one, so a crash mid-write never leaves a half-written file.
 *
 * Used for the play queue, play history, playlists, saved lyrics and the
 * Plex library: each small enough that rewriting the whole file on each
 * change is simpler (and as fast) as a database.
 *
 *   write(value) ──▶ name.json.tmp ──rename──▶ name.json   (atomic on Android's file systems)
 *
 * Every call hops to Dispatchers.IO itself, so callers can use it from any
 * coroutine, including the main thread.
 */
internal class JsonFile<T>(val file: File, private val serializer: KSerializer<T>) {

    /** True if the file is there. A cheap check (no read), fine on the main thread. */
    fun exists(): Boolean = file.exists()

    /** The saved value, or null if there's no file or it can't be read. */
    suspend fun read(): T? = withContext(Dispatchers.IO) {
        runCatching { StorageJson.decodeFromString(serializer, file.readText()) }.getOrNull()
    }

    suspend fun write(value: T) = withContext(Dispatchers.IO) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(StorageJson.encodeToString(serializer, value))
            tmp.renameTo(file)
        }
    }

    suspend fun delete() = withContext(Dispatchers.IO) { file.delete() }
}
