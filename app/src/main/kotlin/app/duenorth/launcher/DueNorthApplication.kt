package app.duenorth.launcher

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.duenorth.launcher.data.apps.AppIconLoader
import app.duenorth.launcher.data.apps.QuickAccessRepository
import app.duenorth.launcher.data.apps.AppsRepository
import app.duenorth.launcher.data.apps.DefaultLauncher
import app.duenorth.launcher.data.background.BackgroundImageRepository
import app.duenorth.launcher.data.music.ArtworkLoader
import app.duenorth.launcher.data.music.LibraryRepository
import app.duenorth.launcher.data.music.MusicPlayer
import app.duenorth.launcher.data.music.MusicPrefs
import app.duenorth.launcher.data.music.QueueStore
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

/**
 * The Application object lives as long as the app process. We use it to hold
 * a tiny hand-written dependency container instead of a DI framework (Hilt,
 * Koin). With a handful of repositories that's simpler to read, and swapping to Hilt
 * later only touches this file and the ViewModel factories.
 *
 * Coming from SaaS: think of [AppContainer] as the app's "service registry".
 */
class DueNorthApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Singletons shared by every screen. Created once, on app start. */
class AppContainer(app: Application) {
    /**
     * Lives as long as the process. For work that must outlive any one screen,
     * like keeping the app list warm. SupervisorJob: one failure doesn't cancel the rest.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository = SettingsRepository(app.settingsDataStore, appScope)
    val settingsBackup = SettingsBackup(app.contentResolver)
    val appsRepository = AppsRepository(app, appScope)
    val appIcons = AppIconLoader(app)                                // neutral app icons for all apps
    val quickAccess = QuickAccessRepository(app, settingsRepository, appsRepository, appScope) // hold the arrow on home
    val backgroundImage = BackgroundImageRepository(app)

    // Music player (feature/music). See data/music/ for how the pieces fit.
    val artwork = ArtworkLoader(app)                                // album art, from the files themselves
    val musicLibrary = LibraryRepository(app, MusicPrefs(app), appScope) // songs, albums, artists
    val musicPlayer = MusicPlayer(app, appScope, QueueStore(app))   // controls PlaybackService

    // Home status lines. See data/status/ for what each one reads and why.
    val deviceStatus = DeviceStatusRepository(app, appScope)        // camera, date, alarm, default apps (no permission)
    val notificationStatus = NotificationStatusRepository(app)      // missed calls, messages (notification access)
    val nowPlaying = NowPlayingRepository(app, notificationStatus, musicPlayer, appScope) // our player, or other apps (notification access)
    val calendar = CalendarRepository(app)                          // today's events (READ_CALENDAR)
    val defaultLauncher = DefaultLauncher(app)                      // are we the home app? (no permission)
}

/** Shortcut for composables: `val container = appContainer()`. */
@Composable
fun appContainer(): AppContainer =
    (LocalContext.current.applicationContext as DueNorthApplication).container
