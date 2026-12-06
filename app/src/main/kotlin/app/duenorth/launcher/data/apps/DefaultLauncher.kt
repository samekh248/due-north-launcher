package app.duenorth.launcher.data.apps

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Is Due North the phone's home app, and how to change that.
 *
 * Android calls "being the default X app" a *role*. The home screen is
 * [RoleManager.ROLE_HOME]. Only one app holds it at a time, and only the user
 * can hand it over, so we never set it ourselves: we ask.
 *
 *   tap "default home app" (off)
 *     └─▶ role dialog: "set due north as your default home app?"   ← createRequestRoleIntent
 *           ├─ yes ──▶ on
 *           └─ no / dialog never shows (Android stops after two "no"s)
 *                 └─▶ next tap opens Settings › Default apps › Home app instead
 *
 *   tap "switch home app"  ──▶ Settings › Default apps › Home app (pick any launcher)
 *
 * Needs no permission: any app may ask for a role, and the user decides.
 * The answer isn't pushed to us, so settings re-reads [isDefault] on resume.
 */
class DefaultLauncher(context: Context) {

    // getSystemService can return null in theory (e.g. a stripped-down device), so we keep it nullable.
    private val roles: RoleManager? = context.getSystemService(RoleManager::class.java)

    /** True when pressing Home opens Due North. */
    fun isDefault(): Boolean = roles?.isRoleHeld(RoleManager.ROLE_HOME) == true

    /**
     * The system's "make this your home app?" dialog, or null if this phone
     * has no home role to ask for (then use [homeSettingsIntent]).
     * Start it with startActivityForResult (in Compose: rememberLauncherForActivityResult).
     */
    fun requestIntent(): Intent? =
        roles?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) }?.createRequestRoleIntent(RoleManager.ROLE_HOME)

    /** Android's own home-app picker: Settings › Apps › Default apps › Home app. */
    fun homeSettingsIntent(): Intent =
        Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The wider Default apps page, for phones whose settings app lacks the home page above. */
    fun defaultAppsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
