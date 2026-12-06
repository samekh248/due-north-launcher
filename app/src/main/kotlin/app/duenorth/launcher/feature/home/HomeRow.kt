package app.duenorth.launcher.feature.home

import androidx.compose.ui.graphics.vector.ImageVector
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.settings.LauncherSettings

/**
 * The built-in rows on home (R7 mockup order). Each opens the user's *default*
 * app for that job (whatever dialer, camera, browser… they've chosen), so
 * Due North never needs to know package names.
 *
 * [alwaysOn] rows can't be switched off in settings › home: phone and
 * messages because a phone should always be able to call and text, and the
 * settings row (not in this enum: it opens our own screen) so you can always
 * get back to settings.
 *
 * What home shows, top to bottom:
 *
 *   built-in rows that are on   music · phone · messages · camera …
 *   your pinned apps            spotify · notion …        (settings › home › pinned apps)
 *   settings                    always last
 */
enum class HomeRow(val label: String, val icon: ImageVector, val alwaysOn: Boolean = false) {
    Music("music", DueNorthIcons.Music),
    Phone("phone", DueNorthIcons.Phone, alwaysOn = true),
    Messages("messages", DueNorthIcons.Messages, alwaysOn = true),
    Camera("camera", DueNorthIcons.Camera),
    Browser("browser", DueNorthIcons.Browser),
    Calendar("calendar", DueNorthIcons.Calendar),
    Maps("maps", DueNorthIcons.Maps),
    ;

    companion object {
        /** The built-in rows home shows with these settings, in order. Pure, so it's unit-tested. */
        fun visible(settings: LauncherSettings): List<HomeRow> =
            entries.filter { it.alwaysOn || it.name !in settings.hiddenHomeRows }
    }
}

/** Shows or hides one row. Rows that are always on ignore it. */
fun LauncherSettings.toggleHomeRow(row: HomeRow): LauncherSettings = when {
    row.alwaysOn -> this
    row.name in hiddenHomeRows -> copy(hiddenHomeRows = hiddenHomeRows - row.name)
    else -> copy(hiddenHomeRows = hiddenHomeRows + row.name)
}
