package app.duenorth.launcher

import app.duenorth.launcher.data.timer.WorkoutTimer
import android.app.Application
import app.duenorth.launcher.data.apps.AppIconLoader
import app.duenorth.launcher.data.apps.AppsRepository
import app.duenorth.launcher.data.apps.DefaultLauncher
import app.duenorth.launcher.data.apps.QuickAccessRepository
import app.duenorth.launcher.data.background.BackgroundImageRepository
import app.duenorth.launcher.data.music.artwork.ArtworkLoader
import app.duenorth.launcher.data.music.library.LibraryRepository
import app.duenorth.launcher.data.music.library.MusicPrefs
import app.duenorth.launcher.data.music.library.MusicQuickAccess
import app.duenorth.launcher.data.music.library.PlayHistory
import app.duenorth.launcher.data.music.library.PlaylistStore
import app.duenorth.launcher.data.music.online.LyricsRepository
import app.duenorth.launcher.data.music.online.OnlineArtwork
import app.duenorth.launcher.data.music.playback.MusicPlayer
import app.duenorth.launcher.data.music.playback.QueueStore
import app.duenorth.launcher.data.music.plex.PlexAccount
import app.duenorth.launcher.data.music.plex.PlexArtwork
import app.duenorth.launcher.data.music.plex.PlexDownloads
import app.duenorth.launcher.data.settings.SettingsBackup
import app.duenorth.launcher.data.settings.SettingsRepository
import app.duenorth.launcher.data.settings.settingsDataStore
import app.duenorth.launcher.data.status.CalendarRepository
import app.duenorth.launcher.data.status.DeviceStatusRepository
import app.duenorth.launcher.data.status.NotificationStatusRepository
import app.duenorth.launcher.data.status.NowPlayingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Singletons shared by every screen. Created once, on app start. */
class AppContainer(app: Application) {
    /**
     * Lives as long as the process. For work that must outlive any one screen,
     * like keeping the app list warm. SupervisorJob: one failure doesn't cancel the rest.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // BOOT_COUNT tells settings when the phone has restarted, so modes can start in your default.
    val settingsRepository = SettingsRepository(app.settingsDataStore, appScope, bootCount(app))
    val settingsBackup = SettingsBackup(app.contentResolver)
    val appsRepository = AppsRepository(app, appScope)
    val appIcons = AppIconLoader(app)                                // neutral app icons for all apps
    val quickAccess = QuickAccessRepository(app, settingsRepository, appsRepository, appScope) // hold the arrow on home
    val backgroundImage = BackgroundImageRepository(app)

    // Music player (feature/music). See data/music/ for how the pieces fit.
    // The only parts of Due North that go online: album art and lyrics look-ups,
    // each behind its own switch in settings › music. Only names are sent.
    val onlineArtwork = OnlineArtwork(app)                          // missing covers (MusicBrainz + Cover Art Archive)
    val lyrics = LyricsRepository(app) { settingsRepository.settings.value?.onlineLyrics == true } // synced lyrics (LRCLIB)
    // Plex: your server's music, streamed or downloaded (data/music/plex/).
    val plex = PlexAccount(app, appScope) { settingsRepository.settings.value?.plexOffline == true } // sign-in, server, its songs
    val plexDownloads = PlexDownloads(app, appScope, plex) {          // songs saved for offline
        (settingsRepository.settings.value?.downloadLimitGb ?: 0) * GIGABYTE
    }
    val plexArtwork = PlexArtwork(app, plex)                        // the server's covers, saved
    val artwork = ArtworkLoader(app, onlineArtwork, plexArtwork) { settingsRepository.settings.value?.onlineAlbumArt == true } // album art
    val musicLibrary = LibraryRepository(
        app, MusicPrefs(app), appScope, artwork, plex, plexDownloads,
        plexOffline = settingsRepository.settings.map { it?.plexOffline == true },
    ) // songs, albums, artists
    val playHistory = PlayHistory(app, appScope)                    // what you've played, on the phone only
    val playlists = PlaylistStore(app, appScope)                    // playlists you made
    val musicQuickAccess = MusicQuickAccess(                         // hold the arrow in a music mode
        settingsRepository, musicLibrary.state, playHistory.plays, playlists.playlists, plex.playlists, appScope,
    )
    val musicPlayer = MusicPlayer(app, appScope, QueueStore(app), playHistory) // controls PlaybackService

    // Home status lines. See data/status/ for what each one reads and why.
    val deviceStatus = DeviceStatusRepository(app, appScope)        // camera, date, alarm, default apps (no permission)
    val notificationStatus = NotificationStatusRepository(app)      // missed calls, messages (notification access)
    val nowPlaying = NowPlayingRepository(app, notificationStatus, musicPlayer, appScope) // our player, or other apps (notification access)
    val calendar = CalendarRepository(app)                          // today's events (READ_CALENDAR)
    val defaultLauncher = DefaultLauncher(app)                      // are we the home app? (no permission)

    // The workout timer on home (feature/timer): shared by the widget and the full-screen clock.
    val workoutTimer = WorkoutTimer(app, appScope)

    init {
        // An app was updated (or installed again): its icon may be new, so
        // drop the cached one. On the main thread: icon views read the
        // loader's version as Compose state.
        appScope.launch(Dispatchers.Main) {
            appsRepository.changedPackages.collect { appIcons.forget(it) }
        }
        // Album art switched on: albums that had no cover get another look.
        appScope.launch {
            settingsRepository.settings.map { it?.onlineAlbumArt }.distinctUntilChanged().collect { artwork.forgetMissing() }
        }
        // Download space limit raised (or removed): carry on with the queue.
        appScope.launch {
            settingsRepository.settings.filterNotNull().map { it.downloadLimitGb }.distinctUntilChanged().collect { plexDownloads.tryNow() }
        }
        // Plex offline mode switched off: catch up with the server. Only on a
        // real on → off switch, not when settings first load at app start
        // (PlexAccount already decides by itself whether a start-up sync is due).
        appScope.launch {
            var wasOffline = false
            settingsRepository.settings.filterNotNull().map { it.plexOffline }.distinctUntilChanged().collect { offline ->
                if (wasOffline && !offline) {
                    artwork.forgetMissing()
                    plex.sync()
                    plexDownloads.resume() // downloads wait while offline mode is on
                }
                wasOffline = offline
            }
        }
    }
}

/**
 * How many times this phone has booted. Readable by any app with no permission
 * (Settings.Global). Null if a device doesn't report it: then modes just stay
 * where you left them.
 */
// Decimal, like the sizes Android shows (Formatter): "32 gb" here matches "32 gb" on screen.
private const val GIGABYTE = 1_000_000_000L

private fun bootCount(app: Application): Int? =
    android.provider.Settings.Global.getInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
