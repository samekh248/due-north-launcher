package app.duenorth.launcher.data.music

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** What was playing, saved so the queue comes back after a restart. */
@Serializable
data class SavedQueue(
    val songs: List<Song>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeat: RepeatMode,
)

/**
 * Saves the queue to one small JSON file in the app's private storage
 * (other apps can't read it). Writes go to a temp file first and are then
 * renamed over the old one, so a crash mid-write never corrupts it.
 */
class QueueStore(context: Context) {
    private val file = File(context.filesDir, "music-queue.json")
    private val json = Json { ignoreUnknownKeys = true }

    fun exists(): Boolean = file.exists()

    suspend fun load(): SavedQueue? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString<SavedQueue>(file.readText()) }.getOrNull()
    }

    suspend fun save(queue: SavedQueue) = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(queue))
            tmp.renameTo(file)
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) { file.delete() }
}
