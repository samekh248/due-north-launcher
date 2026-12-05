package app.duenorth.launcher.data.music

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Reads songs from ONE folder the user picked with Android's folder picker
 * (the Storage Access Framework). This needs no permission: picking the
 * folder is the permission, and it covers only that folder.
 *
 * The catch: Android has no index for it, so we walk the folder ourselves
 * and read each file's tags. Reading tags costs ~20–50 ms a file, so results
 * are cached on disk keyed by (file, last-modified). The first scan of a big
 * folder takes a while; after that only new or changed files are read.
 *
 * Emits the cached songs immediately (instant start), then the fresh scan.
 */
class FolderSource(private val context: Context) {

    private val cacheFile = File(context.filesDir, "music-folder-cache.json")
    private val json = Json { ignoreUnknownKeys = true }

    fun songs(treeUri: Uri): Flow<List<Song>> = flow {
        val cached = readCache()
        if (cached.treeUri == treeUri.toString() && cached.entries.isNotEmpty()) {
            emit(cached.entries.map { it.song })
        }
        val fresh = scan(treeUri, cached.takeIf { it.treeUri == treeUri.toString() })
        writeCache(fresh)
        emit(fresh.entries.map { it.song })
    }.flowOn(Dispatchers.IO)

    private suspend fun scan(treeUri: Uri, previous: FolderCache?): FolderCache {
        val known = previous?.entries?.associateBy { it.song.id }.orEmpty()
        val results = ArrayList<CachedSong>()
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val pending = ArrayDeque(listOf(rootId))
        val retriever = MediaMetadataRetriever()
        try {
            while (pending.isNotEmpty()) {
                currentCoroutineContext().ensureActive() // stop promptly if the user picks another folder
                val parentId = pending.removeFirst()
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
                context.contentResolver.query(children, COLUMNS, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val docId = c.getString(0)
                        val mime = c.getString(1) ?: ""
                        val name = c.getString(2) ?: ""
                        val modified = c.getLong(3)
                        when {
                            mime == DocumentsContract.Document.MIME_TYPE_DIR -> pending += docId
                            mime.startsWith("audio/") -> {
                                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                val id = uri.toString()
                                val reuse = known[id]?.takeIf { it.modified == modified }
                                results += reuse ?: CachedSong(readTags(retriever, uri, id, name), modified)
                            }
                        }
                    }
                }
            }
        } finally {
            retriever.release()
        }
        return FolderCache(treeUri.toString(), results)
    }

    private fun readTags(retriever: MediaMetadataRetriever, uri: Uri, id: String, fileName: String): Song {
        fun tag(key: Int): String? = runCatching { retriever.extractMetadata(key) }.getOrNull().cleanTag()
        runCatching { retriever.setDataSource(context, uri) }
        val artist = tag(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: UNKNOWN_ARTIST
        // "2/12" → 2. Disc numbers look the same ("1/2").
        val track = tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 0
        val disc = tag(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 1
        return Song(
            id = id,
            title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: fileName.substringBeforeLast('.'),
            artist = artist,
            album = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: UNKNOWN_ALBUM,
            albumArtist = tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST) ?: artist,
            durationMs = tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
            track = track,
            disc = disc,
            year = tag(MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull() ?: 0,
            addedAtSec = System.currentTimeMillis() / 1000,
            artworkKey = ArtworkLoader.embeddedKey(id),
        )
    }

    private fun readCache(): FolderCache =
        runCatching { json.decodeFromString<FolderCache>(cacheFile.readText()) }.getOrDefault(FolderCache("", emptyList()))

    private fun writeCache(cache: FolderCache) {
        runCatching {
            // Write to a temp file, then rename: a crash mid-write can't leave a half-written cache.
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(json.encodeToString(cache))
            tmp.renameTo(cacheFile)
        }
    }

    @Serializable
    private data class FolderCache(val treeUri: String, val entries: List<CachedSong>)

    @Serializable
    private data class CachedSong(val song: Song, val modified: Long)

    private companion object {
        val COLUMNS = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
    }
}
