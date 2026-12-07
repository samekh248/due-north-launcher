package app.duenorth.launcher.data.music.playback

import android.content.Context
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.storage.JsonFile
import java.io.File
import kotlinx.serialization.Serializable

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
 * Saves the queue to one small JSON file in the app's private storage.
 * [JsonFile] does the safe writing (temp file, then rename).
 */
class QueueStore(context: Context) {
    private val file = JsonFile(File(context.filesDir, "music-queue.json"), SavedQueue.serializer())

    fun exists(): Boolean = file.exists()

    suspend fun load(): SavedQueue? = file.read()

    suspend fun save(queue: SavedQueue) {
        file.write(queue)
    }

    suspend fun clear() {
        file.delete()
    }
}
