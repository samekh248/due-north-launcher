package app.duenorth.launcher.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import app.duenorth.launcher.core.designsystem.ArrowMenuTokens
import app.duenorth.launcher.data.settings.SavedList
import app.duenorth.launcher.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/*
 * Quick access: the apps that bloom out when you hold the arrow on home.
 * The one place that knows what's in it, so all apps, home rows, the
 * bubbles themselves and settings all agree.
 *
 *   settings.arrowShortcuts ──┐
 *   installed apps ───────────┼──▶ shortcuts (StateFlow, in order)
 *   your default apps ────────┘
 *
 * Until you choose, it offers your default camera, maps, calendar, browser
 * and music apps. The first time you add or remove one, those defaults are
 * written down as your own list, so what you see doesn't jump.
 */
class QuickAccessRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    apps: AppsRepository,
    appScope: CoroutineScope,
) {
    private val installedApps = apps.apps

    /** Default app packages, re-asked whenever apps change (you might have picked a new browser). */
    private val defaults: StateFlow<List<String>> = apps.apps
        .map { withContext(Dispatchers.Default) { defaultPackages(context) } }
        .stateIn(appScope, SharingStarted.Eagerly, emptyList())

    /** What's in quick access right now, in order (slot 1 first). */
    val shortcuts: StateFlow<List<LaunchableApp>> =
        combine(settings.settings, apps.apps, defaults) { s, installed, d ->
            resolve(s?.arrowShortcuts.orEmpty(), installed.orEmpty(), d)
        }.stateIn(appScope, SharingStarted.Eagerly, emptyList())

    fun contains(app: LaunchableApp): Boolean = shortcuts.value.any { it.settingsKey == app.settingsKey }

    val isFull: Boolean get() = shortcuts.value.size >= MAX

    // Each mode has its own quick access: these change the mode you're in.
    fun add(app: LaunchableApp) = settings.update { s ->
        s.editMode { it.copy(quickAccess = QuickAccessList.add(written(it.quickAccess), app.settingsKey, MAX)) }
    }

    fun remove(app: LaunchableApp) = settings.update { s ->
        s.editMode { it.copy(quickAccess = QuickAccessList.remove(written(it.quickAccess), app.settingsKey)) }
    }

    /** One place earlier round the arrow (towards slot 1). */
    fun moveEarlier(app: LaunchableApp) = settings.update { s ->
        s.editMode { it.copy(quickAccess = SavedList.moveUp(written(it.quickAccess), app.settingsKey)) }
    }

    /** What's showing, written down as yours (see [QuickAccessList.editable]). */
    private fun written(saved: List<String>): List<String> = QuickAccessList.editable(
        saved = saved,
        defaults = shortcuts.value.map { it.settingsKey },
        installed = installedApps.value.orEmpty().mapTo(HashSet()) { it.settingsKey },
        max = MAX,
    )

    companion object {
        /** Apps that fit: the arc's last bubble is always settings (see ArrowShortcuts.kt). */
        const val MAX = ArrowMenuTokens.MAX_SHORTCUTS - 1

        /** Apps that fit in the inner ring alone. Automatic picks stop here, so the second ring only opens when you fill it. */
        const val ONE_RING = ArrowMenuTokens.RING_CAPACITY - 1

        /** Your picks in order (uninstalled ones drop out), or the defaults if you've never picked. */
        fun resolve(saved: List<String>, installed: List<LaunchableApp>, defaultPackages: List<String>): List<LaunchableApp> {
            val unique = installed.distinctBy { it.settingsKey } // personal profile first, see AppsRepository
            val apps = if (saved.isNotEmpty()) {
                SavedList.resolve(saved, unique) { it.settingsKey }
            } else {
                defaultPackages.mapNotNull { pkg -> unique.firstOrNull { it.componentName.packageName == pkg } }.distinct()
            }
            return apps.take(MAX)
        }

        /**
         * Packages of your default camera, maps, calendar, browser and music
         * apps, in that order. Asks the package manager: call it off the main thread.
         */
        fun defaultPackages(context: Context): List<String> {
            val defaults = DefaultAppResolver(context)
            val camera = context.packageManager
                .resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
            return listOfNotNull(
                camera,
                defaults.packageFor(DefaultAppResolver.Job.Maps),
                defaults.packageFor(DefaultAppResolver.Job.Calendar),
                defaults.packageFor(DefaultAppResolver.Job.Browser),
                defaults.packageFor(DefaultAppResolver.Job.Music),
            ).distinct()
        }
    }
}

/**
 * The saved quick access list's rules, as plain Kotlin (see QuickAccessListTest).
 *
 * An empty saved list means "use the defaults", so emptying it by removing
 * your last shortcut would bring the defaults back. Instead it saves
 * [NONE], a word that matches no app: the list is yours, and it's empty.
 */
object QuickAccessList {
    const val NONE = "none"

    /**
     * The list a change starts from: the apps you can see, in order.
     * Still on defaults ([saved] empty), that writes the [defaults] down as
     * yours. Already yours, it drops apps that aren't [installed] and any past
     * [max], so removing one bubble never makes a hidden app pop in, and a
     * hidden one never makes the list "full".
     */
    fun editable(saved: List<String>, defaults: List<String>, installed: Set<String>, max: Int): List<String> = when {
        saved.isEmpty() -> defaults
        saved == listOf(NONE) -> saved
        else -> saved.filter { it in installed }.take(max)
    }

    fun add(list: List<String>, key: String, max: Int): List<String> =
        SavedList.addUpTo(list - NONE, key, max)

    fun remove(list: List<String>, key: String): List<String> =
        SavedList.remove(list, key).ifEmpty { listOf(NONE) }

    /** True once you've chosen your own (even if you chose none). */
    fun isChosen(list: List<String>): Boolean = list.isNotEmpty()
}
