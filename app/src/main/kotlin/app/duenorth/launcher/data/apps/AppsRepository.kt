package app.duenorth.launcher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.util.Log
import app.duenorth.launcher.SettingsShortcut
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Lists and launches installed apps, using [LauncherApps]: the system API made
 * for launchers. It covers work profiles and needs no permission.
 */
class AppsRepository(context: Context, appScope: CoroutineScope) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val packageManager = context.packageManager
    private val ownPackage = context.packageName

    private val _changedPackages = MutableSharedFlow<String>(extraBufferCapacity = 64)

    /**
     * The package name of each app that was installed, updated or changed
     * (an update can bring a new icon). AppContainer passes these on to
     * AppIconLoader, so cached icons don't go stale.
     */
    val changedPackages: SharedFlow<String> = _changedPackages.asSharedFlow()

    /**
     * A live list of apps (null until the first load finishes). It updates
     * whenever an app is installed, removed or updated. No polling.
     *
     * It's a StateFlow kept warm in the app-wide scope, so opening all apps is
     * instant: the list is already in memory, not loaded on demand.
     *
     * How it works: `callbackFlow` turns the old-style callback API into a Flow.
     * The callback only sends a "something changed" signal; the actual
     * (slow-ish) loading happens in `map`, on a background thread (`flowOn`).
     * `conflate` drops stale signals if several arrive while we're loading.
     */
    val apps: StateFlow<List<LaunchableApp>?> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) { changed(packageName) }
            override fun onPackageRemoved(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackageChanged(packageName: String, user: UserHandle) { changed(packageName) }
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
                packageNames.forEach { _changedPackages.tryEmit(it) }
                trySend(Unit)
            }

            /** Reload the list, and tell the icon cache this app's icon may be new. */
            private fun changed(packageName: String) {
                _changedPackages.tryEmit(packageName)
                trySend(Unit)
            }
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) { trySend(Unit) }
        }
        trySend(Unit) // initial load
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        awaitClose { launcherApps.unregisterCallback(callback) }
    }
        .conflate()
        .map<Unit, List<LaunchableApp>?> { loadApps() }
        .flowOn(Dispatchers.IO)
        .stateIn(appScope, SharingStarted.Eagerly, initialValue = null)

    /**
     * Package names of apps that look like messengers, for the suggestions in
     * settings › home › messaging apps. Recomputed whenever apps change.
     *
     *   apps that can text a phone number (handle "smsto:")      ┐
     *   apps that call themselves the messaging app              ├─▶ suggestions
     *   well-known messengers (MessagingApps.KnownMessengers)    ┘
     *
     * Android 11+ hides other apps' details unless the manifest declares what
     * we look for (`<queries>`). We already ask to see every app with a
     * launcher icon, and that covers these lookups too: no permission needed.
     */
    val messengerPackages: StateFlow<Set<String>> = apps
        .map { messengerPackagesNow() }
        .flowOn(Dispatchers.IO)
        .stateIn(appScope, SharingStarted.Eagerly, initialValue = MessagingApps.KnownMessengers)

    private fun messengerPackagesNow(): Set<String> {
        val texting = packageManager.queryIntentActivities(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")), 0)
        val messaging = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            0,
        )
        return (texting + messaging).map { it.activityInfo.packageName }.toSet() + MessagingApps.KnownMessengers
    }

    private fun loadApps(): List<LaunchableApp> =
        launcherApps.profiles.flatMap { user ->
            launcherApps.getActivityList(null, user).map { info ->
                LaunchableApp(
                    label = info.label.toString(),
                    componentName = info.componentName,
                    user = user,
                )
            }
        }.filterNot {
            // Don't list ourselves (the home screen), except "DN Launcher Settings".
            it.componentName.packageName == ownPackage && it.componentName.className != SettingsShortcut.CLASS_NAME
        }

    /**
     * Opens [app]. [sourceBounds] (on-screen rect of the tapped row) lets the
     * system animate the app window out of that spot; [options] carries the
     * clip-reveal animation (see core/util/LaunchAnimation.kt).
     * Returns false if the app vanished in the meantime.
     */
    fun launch(app: LaunchableApp, sourceBounds: Rect? = null, options: Bundle? = null): Boolean = try {
        launcherApps.startMainActivity(app.componentName, app.user, sourceBounds, options)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "App no longer launchable: ${app.componentName}", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Not allowed to launch: ${app.componentName}", e)
        false
    }

    /** Opens Android's page about [app] (storage, notifications, uninstall…). No permission needed. */
    fun openAppInfo(app: LaunchableApp, sourceBounds: Rect? = null) {
        try {
            launcherApps.startAppDetailsActivity(app.componentName, app.user, sourceBounds, null)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to open app info: ${app.componentName}", e)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app info page for: ${app.componentName}", e)
        }
    }

    private companion object {
        const val TAG = "AppsRepository"
    }
}
