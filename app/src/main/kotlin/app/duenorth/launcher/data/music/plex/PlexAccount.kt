package app.duenorth.launcher.data.music.plex

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Immutable
import app.duenorth.launcher.BuildConfig
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.library.UNKNOWN_ALBUM
import app.duenorth.launcher.data.music.library.UNKNOWN_ARTIST
import app.duenorth.launcher.data.music.online.OnlineHttp
import app.duenorth.launcher.data.storage.JsonFile
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A Plex Media Server you can reach with your account. */
@Immutable
@Serializable
data class PlexServer(val id: String, val name: String, val owned: Boolean)

/** One music library on the server ("music", "audiobooks"). [key] is Plex's section id. */
@Immutable
@Serializable
data class PlexLibrary(val key: String, val name: String)

/** A library's songs, kept apart so hiding a library works offline without a re-sync. */
@Serializable
private data class LibrarySongs(val key: String, val songs: List<Song>)

/**
 * A playlist on your Plex server (the ones Plexamp and Plex show). Read-only
 * here: edit it in Plexamp and it updates at the next sync.
 */
@Immutable
@Serializable
data class PlexPlaylist(
    /** "plex-playlist:<ratingKey>", so it can't be mistaken for one of yours. */
    val id: String,
    val name: String,
    val songIds: List<String>,
    /** Smart playlists are rules on the server ("rated 5 stars"); we show their current songs. */
    val smart: Boolean = false,
) {
    companion object {
        const val ID_PREFIX = "plex-playlist:"
    }
}

/** Where you are with Plex. Settings › music draws one row per state. */
sealed interface PlexState {
    data object SignedOut : PlexState

    /** The browser is open on plex.tv; we're waiting for you to approve. */
    data object SigningIn : PlexState

    data class SignedIn(
        val servers: List<PlexServer> = emptyList(),
        val server: PlexServer? = null,
        val syncing: Boolean = false,
        val songCount: Int = 0,
        val syncedAtSec: Long = 0,
        /** Every music library on the chosen server (known after the first sync). */
        val libraries: List<PlexLibrary> = emptyList(),
        /** Keys of the libraries you switched off. New libraries start on. */
        val hiddenLibraries: Set<String> = emptySet(),
        /** Something went wrong last time ("can't reach your server"), or null. */
        val problem: String? = null,
    ) : PlexState
}

/**
 * Your Plex account and server: signing in, finding the server, and reading
 * its music into songs the library can show.
 *
 *  Sign in (no password typed into Due North):
 *    1. ask plex.tv for a one-time code           POST plex.tv/api/v2/pins
 *    2. open app.plex.tv/auth in a browser tab     you sign in there and approve
 *    3. check the code every second                GET  plex.tv/api/v2/pins/<id>
 *       → it comes back with a token, kept encrypted (SecretStore)
 *
 *  Then:
 *    servers   GET clients.plex.tv/api/v2/resources   (every server you can use)
 *    connect   try its addresses, nearest first, keep the first that answers
 *    sync      GET <server>/library/sections/<id>/all?type=10  (every track)
 *              → saved to files/music/plex-library.json, so browsing works offline
 *
 * What Plex receives: the app's name and version and a random id made on
 * this phone (Plex shows it under "authorized devices", where you can revoke it).
 */
class PlexAccount(
    private val context: Context,
    appScope: CoroutineScope,
    /** settings › music › plex offline mode: no syncing, no streaming. */
    private val offline: () -> Boolean,
) {
    /**
     * Every change to this class's state runs here, one piece of code at a
     * time (limitedParallelism(1) = a queue of one). Sign-in, sync and the
     * library switches can then never trip over each other on two threads.
     * Waiting on the network doesn't block the queue: a coroutine that's
     * suspended lets the next one run.
     */
    private val scope = CoroutineScope(appScope.coroutineContext + Dispatchers.Default.limitedParallelism(1))

    private val json = Json { ignoreUnknownKeys = true }
    private val secrets = SecretStore(context, "plex-secrets")
    // v2: songs grouped by library (v1 was one flat list; it's re-synced once).
    private val savedSongs = JsonFile(File(context.filesDir, "music/plex-library-v2.json"), ListSerializer(LibrarySongs.serializer()))
    private val savedPlaylists = JsonFile(File(context.filesDir, "music/plex-playlists.json"), ListSerializer(PlexPlaylist.serializer()))

    private val _playlists = MutableStateFlow<List<PlexPlaylist>>(emptyList())
    /** Your server's music playlists, from the last sync (so they're there offline too). */
    val playlists: StateFlow<List<PlexPlaylist>> = _playlists.asStateFlow()
    private val savedSetup = JsonFile(File(context.filesDir, "music/plex.json"), Setup.serializer())

    /** Not secret: which server, and how to reach it. */
    @Serializable
    private data class Setup(
        val clientId: String = UUID.randomUUID().toString(),
        val servers: List<PlexServer> = emptyList(),
        val serverId: String? = null,
        val baseUrl: String? = null,
        val syncedAtSec: Long = 0,
        val libraries: List<PlexLibrary> = emptyList(),
        /** Stored as "switched off" so a library added on the server shows up on its own. */
        val hiddenLibraries: Set<String> = emptySet(),
    )

    /** Secret: your account token, and the chosen server's own token. */
    @Serializable
    private data class Secrets(val userToken: String, val serverToken: String? = null)

    // Written only inside [scope]; @Volatile so the player service's thread
    // (streamUrl, artworkUrl) always reads the latest values.
    @Volatile
    private var setup = Setup()
    @Volatile
    private var tokens: Secrets? = null

    private val _state = MutableStateFlow<PlexState>(PlexState.SignedOut)
    val state: StateFlow<PlexState> = _state.asStateFlow()

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    /** Every track on the chosen server (from the last sync, so it's there offline too). */
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    /**
     * Songs by id, for quick look-ups from the player service and downloads.
     * Includes switched-off libraries, so a download from one still plays.
     */
    @Volatile
    private var songsById: Map<String, Song> = emptyMap()

    /** Every synced library's songs, shown or not. */
    private var byLibrary: List<LibrarySongs> = emptyList()

    /** Playlists as the server sent them, before hiding songs from switched-off libraries. */
    private var serverPlaylists: List<PlexPlaylist> = emptyList()

    private fun setLibraries(list: List<LibrarySongs>) {
        byLibrary = list
        songsById = list.flatMap { it.songs }.associateBy { it.id }
        publish()
    }

    private fun setPlaylists(list: List<PlexPlaylist>) {
        serverPlaylists = mergeDuplicates(list)
        publish()
    }

    /**
     * Works out what the rest of the app sees: songs from the libraries
     * you've left on, and playlists trimmed to those songs (a playlist with
     * nothing left disappears).
     */
    private fun publish() {
        val visible = byLibrary.filter { it.key !in setup.hiddenLibraries }.flatMap { it.songs }.distinctBy { it.id }
        _songs.value = visible
        val ids = visible.mapTo(HashSet()) { it.id }
        _playlists.value = serverPlaylists
            .map { p -> p.copy(songIds = p.songIds.filter { it in ids }) }
            .filter { it.songIds.isNotEmpty() }
    }

    private var signIn: Job? = null

    /** Done once the saved account, songs and playlists are read from disk (see init). */
    private val loaded = CompletableDeferred<Unit>()

    /**
     * Waits until the saved account and songs are read. Background work (the
     * download worker) can start in a fresh process, before init has finished:
     * without this it would see "no songs, not signed in".
     */
    suspend fun awaitLoaded() = loaded.await()

    init {
        scope.launch {
            try { load() } finally { loaded.complete(Unit) }
        }
    }

    private suspend fun load() {
        setup = savedSetup.read() ?: Setup().also { savedSetup.write(it) }
        tokens = withContext(Dispatchers.IO) { secrets.read() }?.let { runCatching { json.decodeFromString(Secrets.serializer(), it) }.getOrNull() }
        if (tokens != null) {
            File(context.filesDir, "music/plex-library.json").delete() // the old v1 copy
            serverPlaylists = mergeDuplicates(savedPlaylists.read().orEmpty())
            setLibraries(savedSongs.read().orEmpty())
            _state.value = signedIn()
            // Fresh copy in the background; the saved one shows meanwhile.
            // The launcher's process restarts often (Android reclaims memory),
            // so a copy from the last hour is fresh enough: no re-download.
            // settings › music › plex › sync now always reads the server.
            if (setup.serverId != null && isStale()) sync()
        }
    }

    // ── Signing in ──────────────────────────────────────────────────────────

    /** Opens plex.tv's sign-in page in a browser tab and waits for you to finish there. */
    fun signIn(activity: Context) {
        signIn?.cancel()
        _state.value = PlexState.SigningIn
        signIn = scope.launch {
            try {
                val pin = json.parseToJsonElement(
                    OnlineHttp.post("https://plex.tv/api/v2/pins?strong=true", plexHeaders()).also { if (!it.ok) throw IOException() }.text,
                ).jsonObject
                val pinId = pin.long("id") ?: throw IOException()
                val code = pin.str("code") ?: throw IOException()
                val url = "https://app.plex.tv/auth#?clientID=${OnlineHttp.encode(setup.clientId)}" +
                    "&code=${OnlineHttp.encode(code)}" +
                    "&context%5Bdevice%5D%5Bproduct%5D=${OnlineHttp.encode(PRODUCT)}"
                withContext(Dispatchers.Main) { openBrowser(activity, url) }

                // Check once a second until you've approved (or the code expires, ~15 min).
                repeat(PIN_CHECKS) {
                    delay(1_000)
                    val check = OnlineHttp.get("https://plex.tv/api/v2/pins/$pinId?code=${OnlineHttp.encode(code)}", plexHeaders())
                    if (check.code == 404) throw IOException("expired")
                    val token = if (check.ok) json.parseToJsonElement(check.text).jsonObject.str("authToken") else null
                    if (token != null) {
                        saveTokens(Secrets(userToken = token))
                        _state.value = signedIn()
                        refreshServers(pickFirst = true)
                        return@launch
                    }
                }
                _state.value = PlexState.SignedOut
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // No connection, or plex.tv answered with something unexpected.
                _state.value = PlexState.SignedOut
            }
        }
    }

    fun cancelSignIn() {
        signIn?.cancel()
        if (_state.value == PlexState.SigningIn) _state.value = PlexState.SignedOut
    }

    /** Forgets the token and the server's songs. Downloads are removed by PlexDownloads. */
    fun signOut() {
        signIn?.cancel()
        scope.launch {
            withContext(Dispatchers.IO) { secrets.clear() }
            tokens = null
            setup = Setup(clientId = setup.clientId)
            savedSetup.write(setup)
            savedSongs.delete()
            savedPlaylists.delete()
            serverPlaylists = emptyList()
            setLibraries(emptyList())
            _state.value = PlexState.SignedOut
        }
    }

    private fun openBrowser(activity: Context, url: String) {
        // A Custom Tab: the browser opens over Due North, already signed in to
        // your Google/Plex accounts, and closing it brings you straight back.
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        if (activity !is android.app.Activity) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { tab.launchUrl(activity, Uri.parse(url)) }
            .onFailure { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ── Servers ─────────────────────────────────────────────────────────────

    /** Picks which server's music to show, then syncs it. */
    fun chooseServer(server: PlexServer) {
        scope.launch {
            // Library keys belong to a server, so the choices start fresh.
            setup = setup.copy(serverId = server.id, baseUrl = null, libraries = emptyList(), hiddenLibraries = emptySet())
            savedSetup.write(setup)
            serverPlaylists = emptyList()
            setLibraries(emptyList())
            savedSongs.delete()
            savedPlaylists.delete()
            _state.value = signedIn()
            sync()
        }
    }

    /**
     * Switches one library on or off. Off takes effect at once (even
     * offline); on shows its songs right away if we have them, and a sync
     * fetches them fresh.
     */
    fun showLibrary(key: String, show: Boolean) {
        scope.launch {
            val hidden = if (show) setup.hiddenLibraries - key else setup.hiddenLibraries + key
            // Keep at least one library on, or there'd be nothing to show.
            if (setup.libraries.isNotEmpty() && setup.libraries.all { it.key in hidden }) return@launch
            setup = setup.copy(hiddenLibraries = hidden)
            savedSetup.write(setup)
            publish()
            val current = _state.value as? PlexState.SignedIn
            _state.value = signedIn().copy(syncing = current?.syncing == true)
            if (show) sync()
        }
    }

    private suspend fun refreshServers(pickFirst: Boolean) {
        val resources = resources() ?: return
        val servers = resources.map { PlexServer(it.str("clientIdentifier").orEmpty(), it.str("name") ?: "plex", it.bool("owned") == true) }
        setup = setup.copy(servers = servers)
        if (pickFirst && setup.serverId == null) setup = setup.copy(serverId = (servers.firstOrNull { it.owned } ?: servers.firstOrNull())?.id)
        savedSetup.write(setup)
        _state.value = signedIn()
        if (setup.serverId != null) sync()
    }

    /** Every server on your account, as plex.tv lists them (with their addresses). */
    private suspend fun resources(): List<JsonObject>? {
        val token = tokens?.userToken ?: return null
        val response = try {
            OnlineHttp.get("https://clients.plex.tv/api/v2/resources?includeHttps=1&includeRelay=1", plexHeaders(token))
        } catch (_: IOException) {
            problem("can't reach plex.tv")
            return null
        }
        if (response.code == 401) {
            signOut() // the token was revoked (e.g. from plex.tv's device list)
            return null
        }
        if (!response.ok) return null
        return json.parseToJsonElement(response.text).jsonArray
            .map { it.jsonObject }
            .filter { it.str("provides").orEmpty().split(',').contains("server") }
    }

    /**
     * Finds an address for the chosen server that answers: on your Wi-Fi the
     * local one (fast), away from home the remote one, Plex's relay last.
     * Plex addresses are https (*.plex.direct), so nothing travels in the clear.
     */
    private suspend fun connect(): Boolean {
        val resource = resources()?.firstOrNull { it.str("clientIdentifier") == setup.serverId } ?: return false
        val serverToken = resource.str("accessToken") ?: tokens?.userToken ?: return false
        val connections = resource["connections"]?.jsonArray.orEmpty().map { it.jsonObject }
            .filter { it.str("protocol") == "https" }
            .sortedBy { c -> if (c.bool("relay") == true) 2 else if (c.bool("local") == true) 0 else 1 }
        for (c in connections) {
            val uri = c.str("uri") ?: continue
            val ok = runCatching { OnlineHttp.get("$uri/identity", plexHeaders(serverToken), connectTimeoutMs = 3_000).ok }.getOrDefault(false)
            if (ok) {
                setup = setup.copy(baseUrl = uri)
                savedSetup.write(setup)
                tokens?.let { saveTokens(it.copy(serverToken = serverToken)) }
                return true
            }
        }
        return false
    }

    // ── Sync ────────────────────────────────────────────────────────────────

    /** Reads every track on the server. A few seconds for a big library; the old list stays up meanwhile. */
    fun sync() {
        scope.launch { syncNow() }
    }

    /** True when the last sync is older than [AUTO_SYNC_AFTER_SEC]. */
    private fun isStale(): Boolean = System.currentTimeMillis() / 1000 - setup.syncedAtSec > AUTO_SYNC_AFTER_SEC

    private suspend fun syncNow() {
        if (offline()) return
        val current = _state.value as? PlexState.SignedIn ?: return
        if (current.syncing) return
        _state.value = current.copy(syncing = true, problem = null)
        val libraries = runCatching { fetchSongs() ?: (if (connect()) fetchSongs() else null) }.getOrNull()
        if (libraries == null) {
            problem("can't reach your server. showing the last copy")
            return
        }
        // Playlists are a bonus: if reading them fails, the songs still count as synced.
        runCatching { fetchPlaylists() }.getOrNull()?.let {
            serverPlaylists = mergeDuplicates(it)
            savedPlaylists.write(it)
        }
        setLibraries(libraries)
        savedSongs.write(libraries)
        setup = setup.copy(syncedAtSec = System.currentTimeMillis() / 1000)
        savedSetup.write(setup)
        _state.value = signedIn()
    }

    /**
     * Reads the server's music libraries, then the tracks of each one that's
     * switched on. Switched-off ones keep their last copy (so switching back
     * on is instant) and aren't downloaded again. Null when the saved
     * address doesn't answer (we then look for another).
     */
    private suspend fun fetchSongs(): List<LibrarySongs>? {
        val base = setup.baseUrl ?: return null
        val token = tokens?.serverToken ?: return null
        val headers = plexHeaders(token)
        val sections = try {
            OnlineHttp.get("$base/library/sections", headers, connectTimeoutMs = 4_000)
        } catch (_: IOException) {
            return null
        }
        if (!sections.ok) return null
        // type "artist" = a music library (Plex names library types after their top level).
        val musicSections = container(sections.text)["Directory"]?.jsonArray.orEmpty()
            .map { it.jsonObject }
            .filter { it.str("type") == "artist" }
            .mapNotNull { d -> d.str("key")?.let { PlexLibrary(it, d.str("title") ?: "music") } }
        setup = setup.copy(libraries = musicSections)
        savedSetup.write(setup)

        val result = ArrayList<LibrarySongs>()
        for (library in musicSections) {
            val section = library.key
            if (section in setup.hiddenLibraries) {
                byLibrary.firstOrNull { it.key == section }?.let(result::add)
                continue
            }
            val songs = ArrayList<Song>()
            var start = 0
            while (true) {
                // type=10 means "tracks"; read in pages so no single answer gets huge.
                val page = OnlineHttp.get(
                    "$base/library/sections/$section/all?type=10&X-Plex-Container-Start=$start&X-Plex-Container-Size=$PAGE",
                    headers,
                )
                if (!page.ok) throw IOException("plex ${page.code}")
                val body = container(page.text)
                val tracks = body["Metadata"]?.jsonArray.orEmpty()
                tracks.mapNotNullTo(songs) { toSong(it.jsonObject) }
                start += tracks.size
                val total = body.int("totalSize") ?: body.int("size") ?: 0
                if (tracks.isEmpty() || start >= total) break
            }
            result += LibrarySongs(section, songs)
        }
        return result
    }

    /**
     * Every music playlist on the server:
     *   GET <server>/playlists?playlistType=audio          the list
     *   GET <server>/playlists/<id>/items                   each one's tracks, in order
     */
    private suspend fun fetchPlaylists(): List<PlexPlaylist>? {
        val base = setup.baseUrl ?: return null
        val headers = plexHeaders(tokens?.serverToken ?: return null)
        val list = OnlineHttp.get("$base/playlists?playlistType=audio", headers)
        if (!list.ok) return null
        return container(list.text)["Metadata"]?.jsonArray.orEmpty().mapNotNull { element ->
            val p = element.jsonObject
            val key = p.str("ratingKey") ?: return@mapNotNull null
            val ids = ArrayList<String>()
            var start = 0
            while (true) {
                val page = OnlineHttp.get("$base/playlists/$key/items?X-Plex-Container-Start=$start&X-Plex-Container-Size=$PAGE", headers)
                if (!page.ok) break
                val body = container(page.text)
                val tracks = body["Metadata"]?.jsonArray.orEmpty()
                tracks.mapNotNullTo(ids) { t -> t.jsonObject.str("ratingKey")?.let { Song.PLEX_ID_PREFIX + it } }
                start += tracks.size
                val total = body.int("totalSize") ?: body.int("size") ?: 0
                if (tracks.isEmpty() || start >= total) break
            }
            PlexPlaylist(
                id = PlexPlaylist.ID_PREFIX + key,
                name = p.str("title") ?: "playlist",
                songIds = ids,
                smart = p.bool("smart") == true,
            )
        }
    }

    /**
     * Plex keeps a separate copy of some playlists per music library (and
     * Plexamp adds its own smart ones to each), so the same name can come back
     * several times. Same name = one playlist, with every copy's songs in
     * order and no repeats.
     */
    private fun mergeDuplicates(playlists: List<PlexPlaylist>): List<PlexPlaylist> =
        playlists.groupBy { it.name.trim().lowercase() }.values.map { copies ->
            if (copies.size == 1) {
                copies.first()
            } else {
                copies.first().copy(
                    songIds = copies.flatMap { it.songIds }.distinct(),
                    smart = copies.any { it.smart },
                )
            }
        }

    /**
     * A Plex playlist's songs that are in [library], in playlist order: the
     * Plex song itself, or the phone's copy where that took its place.
     *
     * Songs the library doesn't hold are left out. In offline mode the library
     * only holds downloaded Plex songs (and the phone's own), so this is then
     * exactly what plays without a connection.
     */
    fun playlistSongs(playlist: PlexPlaylist, library: app.duenorth.launcher.data.music.library.MusicLibrary): List<Song> =
        playlist.songIds.mapNotNull { id -> library.song(id) ?: song(id)?.let(library::sameSongAs) }

    fun playlist(id: String): PlexPlaylist? = _playlists.value.firstOrNull { it.id == id }

    private fun toSong(t: JsonObject): Song? {
        val key = t.str("ratingKey") ?: return null
        val part = t["Media"]?.jsonArray?.firstOrNull()?.jsonObject?.get("Part")?.jsonArray?.firstOrNull()?.jsonObject
        val path = part?.str("key") ?: return null
        val albumArtist = t.str("grandparentTitle") ?: UNKNOWN_ARTIST
        return Song(
            id = Song.PLEX_ID_PREFIX + key,
            title = t.str("title") ?: "untitled",
            // originalTitle is the track's own artist on compilations.
            artist = t.str("originalTitle") ?: albumArtist,
            album = t.str("parentTitle") ?: UNKNOWN_ALBUM,
            albumArtist = albumArtist,
            durationMs = t.long("duration") ?: 0,
            track = t.int("index") ?: 0,
            disc = t.int("parentIndex") ?: 1,
            year = t.int("parentYear") ?: t.int("year") ?: 0,
            addedAtSec = t.long("addedAt") ?: 0,
            artworkKey = (t.str("parentThumb") ?: t.str("thumb"))?.let { ART_PREFIX + it } ?: "",
            remotePath = path,
        )
    }

    // ── Used by the player, downloads and artwork ───────────────────────────

    /** The stream URL for a Plex song, or null when we're not set up. */
    fun streamUrl(song: Song): String? = streamUrl(song.remotePath)

    /** The stream URL for a file path on the server ("/library/parts/…"). */
    fun streamUrl(remotePath: String): String? {
        if (offline()) return null // offline mode: only downloads play
        val base = setup.baseUrl ?: return null
        val token = tokens?.serverToken ?: return null
        if (remotePath.isEmpty()) return null
        return "$base${remotePath}?X-Plex-Token=${OnlineHttp.encode(token)}&X-Plex-Client-Identifier=${OnlineHttp.encode(setup.clientId)}"
    }

    /** True in settings › music › plex offline mode: nothing streams or downloads. */
    val isOffline: Boolean get() = offline()

    /** Looks a Plex song up by id (for the player service, which only gets ids). */
    fun song(id: String): Song? = songsById[id]

    /** A square cover from the server, sized by Plex itself. Key: "plexart:/library/metadata/…/thumb/…". */
    fun artworkUrl(key: String, sizePx: Int): String? {
        if (offline()) return null
        val base = setup.baseUrl ?: return null
        val token = tokens?.serverToken ?: return null
        val path = key.removePrefix(ART_PREFIX)
        return "$base/photo/:/transcode?width=$sizePx&height=$sizePx&minSize=1&upscale=1&url=${OnlineHttp.encode(path)}" +
            "&X-Plex-Token=${OnlineHttp.encode(token)}"
    }

    // ── Bits ────────────────────────────────────────────────────────────────

    private fun signedIn(): PlexState.SignedIn = PlexState.SignedIn(
        servers = setup.servers,
        server = setup.servers.firstOrNull { it.id == setup.serverId },
        songCount = _songs.value.size,
        syncedAtSec = setup.syncedAtSec,
        libraries = setup.libraries,
        hiddenLibraries = setup.hiddenLibraries,
    )

    private fun problem(text: String) {
        _state.update { (it as? PlexState.SignedIn)?.copy(syncing = false, problem = text) ?: it }
    }

    private suspend fun saveTokens(value: Secrets) {
        tokens = value
        withContext(Dispatchers.IO) { secrets.write(json.encodeToString(Secrets.serializer(), value)) }
    }

    /** The headers every Plex request carries: who's asking. Nothing personal. */
    private fun plexHeaders(token: String? = null): Map<String, String> = buildMap {
        put("Accept", "application/json")
        put("X-Plex-Product", PRODUCT)
        put("X-Plex-Version", BuildConfig.VERSION_NAME)
        put("X-Plex-Client-Identifier", setup.clientId)
        put("X-Plex-Platform", "Android")
        put("X-Plex-Device", "Android")
        put("X-Plex-Device-Name", PRODUCT)
        if (token != null) put("X-Plex-Token", token)
    }

    private fun container(text: String): JsonObject =
        json.parseToJsonElement(text).jsonObject["MediaContainer"]?.jsonObject ?: JsonObject(emptyMap())

    companion object {
        const val PRODUCT = "Due North"
        const val ART_PREFIX = "plexart:"
        private const val PIN_CHECKS = 900 // 15 minutes at one a second
        private const val PAGE = 1_000
        /** Plex is read again by itself at most this often (on app start, or after offline mode). */
        private const val AUTO_SYNC_AFTER_SEC = 60 * 60L
    }
}

private fun JsonObject.str(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.long(key: String): Long? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.longOrNull
private fun JsonObject.int(key: String): Int? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
private fun JsonObject.bool(key: String): Boolean? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull
