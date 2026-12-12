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
 * [startsOff] rows (the workout timer) are the other way round: off until
 * you switch them on, except where a mode turns them on out of the box
 * (Modes.defaultAddedRows: the timer in workout).
 *
 * What home shows, top to bottom:
 *
 *   built-in rows that are on   timer · music · phone · messages · camera …
 *   your pinned apps            spotify · notion …        (settings › home › pinned apps)
 *   settings                    always last
 */
enum class HomeRow(
    val label: String,
    val icon: ImageVector,
    val essential: Boolean = false,
    val startsOff: Boolean = false,
) {
    /** The workout timer (feature/timer): a live clock widget, not an app. */
    Timer("timer", DueNorthIcons.Timer, startsOff = true),
    Music("music", DueNorthIcons.Music),
    Phone("phone", DueNorthIcons.Phone, essential = true),
    Messages("messages", DueNorthIcons.Messages, essential = true),
    Camera("camera", DueNorthIcons.Camera),
    Browser("browser", DueNorthIcons.Browser),
    Calendar("calendar", DueNorthIcons.Calendar),
    Maps("maps", DueNorthIcons.Maps),
    ;

    /** Whether [mode] shows this row. */
    fun isOnIn(mode: LauncherMode): Boolean = when {
        lockedIn(mode) -> true
        startsOff -> name in mode.shownAddedRows
        else -> name !in mode.hiddenHomeRows
    }

    /** True when this row can't be hidden in [mode]: phone and messages, in everyday only. */
    fun lockedIn(mode: LauncherMode): Boolean = essential && mode.id == Modes.EVERYDAY

    companion object {
        /** The built-in rows home shows in the mode you're in, in order. Pure, so it's unit-tested. */
        fun visible(settings: LauncherSettings): List<HomeRow> = visible(settings.mode)

        /** The built-in rows [mode] shows, in order. */
        fun visible(mode: LauncherMode): List<HomeRow> =
            entries.filter { it.isOnIn(mode) }
    }
}

/** Shows or hides one row in this mode. Rows locked in this mode ignore it. */
fun LauncherMode.toggleHomeRow(row: HomeRow): LauncherMode = when {
    row.lockedIn(this) -> this
    row.startsOff -> {
        val shown = shownAddedRows
        copy(addedHomeRows = if (row.name in shown) shown - row.name else shown + row.name)
    }
    row.name in hiddenHomeRows -> copy(hiddenHomeRows = hiddenHomeRows - row.name)
    else -> copy(hiddenHomeRows = hiddenHomeRows + row.name)
}
