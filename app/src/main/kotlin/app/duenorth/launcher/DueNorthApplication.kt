package app.duenorth.launcher

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.duenorth.launcher.data.apps.AppsRepository
import app.duenorth.launcher.data.settings.SettingsRepository
import app.duenorth.launcher.data.settings.settingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The Application object lives as long as the app process. We use it to hold
 * a tiny hand-written dependency container instead of a DI framework (Hilt,
 * Koin). With two repositories that's simpler to read, and swapping to Hilt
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
    val appsRepository = AppsRepository(app, appScope)
}

/** Shortcut for composables: `val container = appContainer()`. */
@Composable
fun appContainer(): AppContainer =
    (LocalContext.current.applicationContext as DueNorthApplication).container
