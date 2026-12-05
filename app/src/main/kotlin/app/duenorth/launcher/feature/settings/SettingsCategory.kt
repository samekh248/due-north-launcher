package app.duenorth.launcher.feature.settings

import androidx.compose.ui.graphics.vector.ImageVector
import app.duenorth.launcher.BuildConfig
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.settings.LauncherSettings

/** The six settings categories (spec "Settings"). */
enum class SettingsCategory(val label: String, val icon: ImageVector) {
    Home("home", DueNorthIcons.Home),
    Look("look", DueNorthIcons.Look),
    Privacy("privacy", DueNorthIcons.Privacy),
    Music("music", DueNorthIcons.Music),
    Accessibility("accessibility", DueNorthIcons.Accessibility),
    About("about", DueNorthIcons.About),
}

/** The accent status line under each category: a summary of its current values. */
fun SettingsCategory.summary(s: LauncherSettings): String = when (this) {
    SettingsCategory.Home -> listOf(
        "status lines ${onOff(s.showStatusLines)}",
        "ghost word ${onOff(s.showGhostWord)}",
    ).joinToString(" · ")
    SettingsCategory.Look -> "${s.themeMode.label} · ${s.accent.label}"
    SettingsCategory.Privacy -> "offline · no permissions"
    SettingsCategory.Music -> if (s.musicOnHome) "now playing on home" else "now playing hidden"
    SettingsCategory.Accessibility -> buildList {
        add("text ${s.textSize.label}")
        add(if (s.reduceMotion) "reduced motion" else "full motion")
        if (s.highContrast) add("high contrast")
    }.joinToString(" · ")
    SettingsCategory.About -> "version ${BuildConfig.VERSION_NAME}"
}

internal fun onOff(value: Boolean) = if (value) "on" else "off"
