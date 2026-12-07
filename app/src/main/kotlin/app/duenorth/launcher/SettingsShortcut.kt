package app.duenorth.launcher

import android.content.Intent

/**
 * "DN Launcher Settings", the entry in the apps list (ours and other
 * launchers'). It's an <activity-alias> in AndroidManifest.xml: another name
 * for MainActivity, so opening it starts (or brings back) MainActivity with
 * the alias as the intent's component. That's how we tell it apart from a
 * plain Home press.
 */
object SettingsShortcut {
    /** The alias's full class name, as it appears in the intent's component. */
    const val CLASS_NAME = "app.duenorth.launcher.SettingsShortcut"

    /** True when [intent] came from tapping "DN Launcher Settings". */
    fun opened(intent: Intent?): Boolean = intent?.component?.className == CLASS_NAME
}
