package app.duenorth.launcher.data.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** One shared JSON setup: tolerant of fields added or removed in later versions. */
internal val MusicJson = Json { ignoreUnknownKeys = true }

/**
 * A value kept as one small JSON file in the app's private storage (other
 * apps can't read it). Writes go to a temp file that is then renamed over
 * the old one, so a crash mid-write never leaves a half-written file.
 *
 * Used for play history and playlists: small enough that rewriting the
 * whole file on each change is simpler (and as fast) as a database.
 */
internal class JsonFile<T>(private val file: File, private val serializer: KSerializer<T>) {

    suspend fun read(): T? = withContext(Dispatchers.IO) {
        runCatching { MusicJson.decodeFromString(serializer, file.readText()) }.getOrNull()
    }

    suspend fun write(value: T) = withContext(Dispatchers.IO) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(MusicJson.encodeToString(serializer, value))
            tmp.renameTo(file)
        }
    }

    suspend fun delete() = withContext(Dispatchers.IO) { file.delete() }
}
