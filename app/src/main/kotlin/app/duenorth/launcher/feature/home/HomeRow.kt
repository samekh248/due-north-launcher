package app.duenorth.launcher.feature.home

import androidx.compose.ui.graphics.vector.ImageVector
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.settings.LauncherMode
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.Modes

/**
 * The built-in rows on home (R7 mockup order). Each opens the user's *default*
 * app for that job (whatever dialer, camera, browser… they've chosen), so
 * Due North never needs to know package names.
 *
 * [essential] rows (phone and messages) can't be switched off in the everyday
 * mode, because your everyday phone should always be able to call and text.
 * Other modes (workout, music, your own) can drop them: everyday is one swipe
 * away in the mode dots. The settings row (not in this enum: it opens our own
 * screen) is always reachable, so you can always get back to settings.
 *
 * What home shows, top to bottom:
 *
 *   built-in rows that are on   music · phone · messages · camera …
 *   your pinned apps            spotify · notion …        (settings › home › pinned apps)
 *   settings                    always last
 */
enum class HomeRow(val label: String, val icon: ImageVector, val essential: Boolean = false) {
    Music("music", DueNorthIcons.Music),
    Phone("phone", DueNorthIcons.Phone, essential = true),
    Messages("messages", DueNorthIcons.Messages, essential = true),
    Camera("camera", DueNorthIcons.Camera),
    Browser("browser", DueNorthIcons.Browser),
    Calendar("calendar", DueNorthIcons.Calendar),
    Maps("maps", DueNorthIcons.Maps),
    ;

    /** True when this row can't be hidden in [mode]: phone and messages, in everyday only. */
    fun lockedIn(mode: LauncherMode): Boolean = essential && mode.id == Modes.EVERYDAY

    companion object {
        /** The built-in rows home shows in the mode you're in, in order. Pure, so it's unit-tested. */
        fun visible(settings: LauncherSettings): List<HomeRow> = visible(settings.mode)

        /** The built-in rows [mode] shows, in order. */
        fun visible(mode: LauncherMode): List<HomeRow> =
            entries.filter { it.lockedIn(mode) || it.name !in mode.hiddenHomeRows }
    }
}

/** Shows or hides one row in this mode. Rows locked in this mode ignore it. */
fun LauncherMode.toggleHomeRow(row: HomeRow): LauncherMode = when {
    row.lockedIn(this) -> this
    row.name in hiddenHomeRows -> copy(hiddenHomeRows = hiddenHomeRows - row.name)
    else -> copy(hiddenHomeRows = hiddenHomeRows + row.name)
}
