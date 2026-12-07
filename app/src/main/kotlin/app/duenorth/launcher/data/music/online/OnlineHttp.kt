package app.duenorth.launcher.data.music.online

import app.duenorth.launcher.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The few web requests the music player makes (album art and lyrics
 * look-ups), in one place so it's easy to see exactly what leaves the phone.
 *
 * Plain HttpURLConnection, built into Android: for a handful of small GETs a
 * networking library (OkHttp, Ktor) would add size without adding much.
 *
 * What's sent: the URL (song / album / artist names) and a User-Agent naming
 * the app and its version. No account, no device id, no cookies.
 */
object OnlineHttp {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 15_000
    /** Big enough for one page of a Plex library listing. */
    private const val MAX_BYTES = 16 * 1024 * 1024

    /** MusicBrainz asks apps to identify themselves; nothing personal goes in here. */
    val userAgent = "DueNorthLauncher/${BuildConfig.VERSION_NAME}"

    /** A finished request: [code] is the HTTP status (200 OK, 404 not found…). */
    class Response(val code: Int, val body: ByteArray) {
        val ok get() = code in 200..299
        val text get() = body.decodeToString()
    }

    /**
     * GETs [url] on a background thread. Throws IOException when there's no
     * connection (the caller treats that as "try again later", not "no result").
     */
    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), connectTimeoutMs: Int = CONNECT_TIMEOUT_MS): Response =
        request("GET", url, headers, connectTimeoutMs)

    /** An empty-bodied POST (Plex's "make me a sign-in code" needs one). */
    suspend fun post(url: String, headers: Map<String, String> = emptyMap()): Response = request("POST", url, headers, CONNECT_TIMEOUT_MS)

    private suspend fun request(method: String, url: String, headers: Map<String, String>, connectTimeoutMs: Int): Response = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true // Cover Art Archive redirects to the Internet Archive
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                val bytes = input.readNBytes(MAX_BYTES + 1)
                if (bytes.size > MAX_BYTES) throw IOException("response too large")
                bytes
            } ?: ByteArray(0)
            Response(code, body)
        } finally {
            connection.disconnect()
        }
    }

    fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    /** A short, stable file name for a cache entry: the SHA-1 of its parts. */
    fun cacheName(vararg parts: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(parts.joinToString("\u0000") { it.lowercase().trim() }.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * MusicBrainz allows one request per second per app. Every caller goes
 * through [run], which waits its turn (a coroutine Mutex: waiting suspends,
 * it never blocks a thread).
 */
internal object MusicBrainzGate {
    private const val SPACING_MS = 1_100L
    private val mutex = Mutex()
    private var last = 0L

    suspend fun <T> run(block: suspend () -> T): T = mutex.withLock {
        val wait = last + SPACING_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        try {
            block()
        } finally {
            last = System.currentTimeMillis()
        }
    }
}
