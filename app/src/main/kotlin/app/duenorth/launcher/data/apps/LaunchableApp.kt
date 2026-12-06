package app.duenorth.launcher.data.apps

import android.content.ComponentName
import android.os.UserHandle

/**
 * One launchable activity: what you'd see as an icon in a normal launcher.
 *
 * [user] matters for work profiles: the same app can be installed twice
 * (personal + work), and each copy must be launched for its own user.
 */
data class LaunchableApp(
    val label: String,
    val componentName: ComponentName,
    val user: UserHandle,
) {
    /** Stable unique id, used as the LazyColumn item key. */
    val key: String = "${componentName.flattenToShortString()}#${user.hashCode()}"

    /** How settings remember this app (see MessagingApps): the component, without the profile. */
    val settingsKey: String get() = componentName.flattenToShortString()
}

/** A letter heading in the A–Z list, with the apps under it. */
data class AppSection(val initial: String, val apps: List<LaunchableApp>)
