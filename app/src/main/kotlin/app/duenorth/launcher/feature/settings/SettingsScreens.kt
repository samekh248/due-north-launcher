package app.duenorth.launcher.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.duenorth.launcher.BuildConfig
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.components.WordSwitchRow
import app.duenorth.launcher.core.designsystem.components.WordTone
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.ThemeMode
import app.duenorth.launcher.data.settings.next

@Composable
private fun settingsViewModel(): SettingsViewModel {
    val container = appContainer()
    return viewModel { SettingsViewModel(container.settingsRepository) }
}

/** settings: the six categories, each with an accent summary of its values. */
@Composable
fun SettingsScreen(onOpenCategory: (SettingsCategory) -> Unit, modifier: Modifier = Modifier) {
    val viewModel = settingsViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: return

    LazyColumn(modifier, contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        items(SettingsCategory.entries, key = { it.name }) { category ->
            ListRow(
                name = category.label,
                icon = category.icon,
                status = category.summary(current),
                onClick = { onOpenCategory(category) },
            )
        }
    }
}

/** settings › category: the actual switches, as words. */
@Composable
fun SettingsCategoryScreen(category: SettingsCategory, modifier: Modifier = Modifier) {
    val viewModel = settingsViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: return
    val rows = rowsFor(category, current, viewModel::update)

    LazyColumn(modifier, contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        items(rows, key = { it.label }) { row ->
            WordSwitchRow(
                label = row.label,
                word = row.word,
                tone = row.tone,
                onClick = row.onClick,
                wordColor = row.wordColor,
            )
        }
    }
}

/** One row on a category screen. Plain data; [WordSwitchRow] draws it. */
private data class SettingRow(
    val label: String,
    val word: String,
    val tone: WordTone,
    val onClick: (() -> Unit)? = null,
    val wordColor: Color? = null,
)

private typealias Update = ((LauncherSettings) -> LauncherSettings) -> Unit

private fun toggle(label: String, value: Boolean, update: Update, flip: (LauncherSettings) -> LauncherSettings) =
    SettingRow(label, onOff(value), if (value) WordTone.Active else WordTone.Inactive, onClick = { update(flip) })

private fun always(label: String) = SettingRow(label, "always", WordTone.Locked)

private fun info(label: String, value: String) = SettingRow(label, value, WordTone.Inactive)

/** What each category contains. Adding a setting = one line here + one field in LauncherSettings. */
@Composable
private fun rowsFor(category: SettingsCategory, s: LauncherSettings, update: Update): List<SettingRow> =
    when (category) {
        SettingsCategory.Home -> listOf(
            toggle("status lines", s.showStatusLines, update) { it.copy(showStatusLines = !it.showStatusLines) },
            toggle("ghost word", s.showGhostWord, update) { it.copy(showGhostWord = !it.showGhostWord) },
        )
        SettingsCategory.Look -> listOf(
            SettingRow("mode", s.themeMode.label, WordTone.Active, onClick = {
                update { it.copy(themeMode = if (it.themeMode == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark) }
            }),
            // The word is drawn in the accent it names, so you preview it as you cycle.
            SettingRow("accent", s.accent.label, WordTone.Active, onClick = {
                update { it.copy(accent = it.accent.next()) }
            }, wordColor = DueNorthTheme.colors.accentText),
        )
        SettingsCategory.Privacy -> listOf(
            always("works offline"),
            always("no internet permission"),
            always("no tracking or analytics"),
        )
        SettingsCategory.Music -> listOf(
            toggle("now playing on home", s.musicOnHome, update) { it.copy(musicOnHome = !it.musicOnHome) },
        )
        SettingsCategory.Accessibility -> listOf(
            SettingRow("text size", s.textSize.label, WordTone.Active, onClick = {
                update { it.copy(textSize = it.textSize.next()) }
            }),
            toggle("reduce motion", s.reduceMotion, update) { it.copy(reduceMotion = !it.reduceMotion) },
            toggle("high contrast", s.highContrast, update) { it.copy(highContrast = !it.highContrast) },
        )
        SettingsCategory.About -> listOf(
            info("version", BuildConfig.VERSION_NAME),
            info("fonts", "outfit · inter"),
            info("licence", "ofl 1.1"),
        )
    }
