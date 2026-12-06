package app.duenorth.launcher.navigation

import androidx.navigation3.runtime.NavKey
import app.duenorth.launcher.feature.settings.SettingsCategory
import kotlinx.serialization.Serializable

/*
 * Every place you can be in the app, as a type. Navigation 3 keeps a plain
 * list of these (the "back stack"); the last one is what's on screen.
 *
 *   home ──(→)─────────────▶ all apps (A–Z, search at the top)
 *    │  ──(music row)─────▶ now playing
 *    └──(settings row)────▶ settings (search at the top) ──▶ settings category
 *
 * @Serializable lets the back stack survive the process being killed in the
 * background (Android does this to save memory) and be restored exactly.
 */

@Serializable
data object HomeRoute : NavKey

@Serializable
data class AllAppsRoute(
    /** Open with the keyboard up, ready to type (kept for a future search gesture). */
    val focusSearch: Boolean = false,
) : NavKey

@Serializable
data object NowPlayingRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data class SettingsCategoryRoute(val category: SettingsCategory) : NavKey
