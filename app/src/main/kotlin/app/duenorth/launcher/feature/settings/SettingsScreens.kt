package app.duenorth.launcher.feature.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.ChoiceRow
import app.duenorth.launcher.core.designsystem.components.ChoiceWord
import app.duenorth.launcher.core.designsystem.components.DetailRow
import app.duenorth.launcher.core.designsystem.components.ExpandableRow
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.components.SearchField
import app.duenorth.launcher.core.designsystem.components.SearchWithList
import app.duenorth.launcher.core.designsystem.components.SettingsSectionHeader
import app.duenorth.launcher.core.designsystem.components.SwatchDot
import app.duenorth.launcher.core.designsystem.components.SwatchRow
import app.duenorth.launcher.core.designsystem.components.TextEntryRow
import app.duenorth.launcher.core.designsystem.components.ToggleRow
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.allapps.AppIconView
import app.duenorth.launcher.feature.home.HomeRow

/** Padding every settings list uses: 24dp sides (rows add 4dp), like home. */
private val ListPadding = PaddingValues(
    start = DueNorthLayout.ContentPadding,
    end = DueNorthLayout.ContentPadding,
    top = DueNorthLayout.ContentPaddingTop,
    bottom = DueNorthLayout.ContentPaddingBottom,
)

@Composable
private fun settingsViewModel(): SettingsViewModel {
    val container = appContainer()
    return viewModel {
        SettingsViewModel(
            container.settingsRepository,
            container.settingsBackup,
            container.backgroundImage,
            container.notificationStatus,
            container.calendar,
            container.defaultLauncher,
            container.appsRepository,
        )
    }
}

/**
 * settings: a search field (at the bottom when one-handed), then the seven categories, each with an accent
 * summary of its current values. Type a few letters and the categories give
 * way to the matching settings, with their real controls, so you can flip
 * one without going into its category.
 */
@Composable
fun SettingsScreen(
    onOpenCategory: (SettingsCategory) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenActiveDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = settingsViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val access by viewModel.access.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val backgroundStatus by viewModel.backgroundStatus.collectAsStateWithLifecycle()
    val messaging by viewModel.messaging.collectAsStateWithLifecycle()
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val shortcuts by viewModel.arrowShortcuts.collectAsStateWithLifecycle()
    val modes by viewModel.modes.collectAsStateWithLifecycle()
    val hidden by viewModel.hidden.collectAsStateWithLifecycle()
    val music = rememberMusicOptions(onOpenDownloads, onOpenActiveDownloads)
    val actions = rememberSettingsActions(viewModel)
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAccess()
        onPauseOrDispose { }
    }
    // rememberSaveable-backed: the query survives going into a category and back.
    val query = rememberTextFieldState()
    // TextFieldState is snapshot state: reading it here recomposes as you type.
    val text = query.text.toString()
    val current = settings ?: return
    val entrance = rememberEntrance()

    val hits = if (text.isBlank()) {
        emptyList()
    } else {
        val all = SettingsCategory.entries.map { it to settingItems(it, current, access, backupStatus, actions, backgroundStatus, messaging, pinned, shortcuts, music, modes, hidden) }
        searchSettings(text, all)
    }

    SearchWithList(
        modifier = modifier,
        // The rows end on the same line as home's, whatever the hand setting.
        listAtBottom = true,
        search = {
            SearchField(
                state = query,
                placeholder = "search settings",
                autoFocus = false,
                modifier = Modifier
                    .padding(horizontal = DueNorthLayout.ContentPadding)
                    .entrance(entrance, 0),
            )
        },
    ) {
        LazyColumn(contentPadding = ListPadding) {
            when {
                // The categories, under their group headings (see SettingsGroup).
                text.isBlank() -> itemsIndexed(CategoryListEntries, key = { _, entry -> entry.key }) { index, entry ->
                    // animateItem: rows slide back into place when the search is cleared.
                    val rowModifier = Modifier.animateItem().entrance(entrance, index + 1)
                    when (entry) {
                        is CategoryListEntry.Heading -> SettingsSectionHeader(entry.group.label, first = index == 0, modifier = rowModifier)
                        is CategoryListEntry.Category -> ListRow(
                            name = entry.category.label,
                            icon = entry.category.icon,
                            status = entry.category.summary(current, access),
                            onClick = { onOpenCategory(entry.category) },
                            modifier = rowModifier,
                        )
                    }
                }
                hits.isEmpty() -> item(key = "no-match") {
                    Hint("no settings match “${text.trim()}”", Modifier.animateItem())
                }
                else -> itemsIndexed(hits, key = { _, hit -> "${hit.category.name}/${hit.item.key}" }) { index, hit ->
                    Column(Modifier.animateItem()) {
                        // Label the category where it changes, like the A–Z headers in all apps.
                        if (index == 0 || hits[index - 1].category != hit.category) SettingsSectionHeader(hit.category.label, first = index == 0)
                        SettingItemRow(hit.item)
                    }
                }
            }
        }
    }
}

/** settings › category: the settings themselves, as words. */
@Composable
fun SettingsCategoryScreen(
    category: SettingsCategory,
    onOpenDownloads: () -> Unit,
    onOpenActiveDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = settingsViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val access by viewModel.access.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val backgroundStatus by viewModel.backgroundStatus.collectAsStateWithLifecycle()
    val messaging by viewModel.messaging.collectAsStateWithLifecycle()
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val shortcuts by viewModel.arrowShortcuts.collectAsStateWithLifecycle()
    val modes by viewModel.modes.collectAsStateWithLifecycle()
    val hidden by viewModel.hidden.collectAsStateWithLifecycle()
    val music = rememberMusicOptions(onOpenDownloads, onOpenActiveDownloads)
    val actions = rememberSettingsActions(viewModel)
    val current = settings ?: return
    val items = settingItems(category, current, access, backupStatus, actions, backgroundStatus, messaging, pinned, shortcuts, music, modes, hidden)
    val entrance = rememberEntrance()

    LazyColumn(
        // Fill the screen so Arrangement.Bottom has room to push the rows down.
        modifier.fillMaxSize(),
        // One-handed: short categories gather at the bottom, within thumb reach.
        verticalArrangement = if (DueNorthTheme.hand.oneHanded) Arrangement.Bottom else Arrangement.Top,
        contentPadding = ListPadding,
    ) {
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            // animateItem: when you move a messenger up, the two rows slide past each other,
            // and added or removed ones fade. With reduce motion, they only fade.
            val fullMotion = DueNorthTheme.motion.fullMotion
            SettingItemRow(
                item,
                Modifier
                    .animateItem(placementSpec = if (fullMotion) spring(stiffness = Spring.StiffnessMediumLow) else null)
                    .entrance(entrance, index),
                firstSection = index == 0,
            )
        }
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = DueNorthTheme.type.status,
        color = DueNorthTheme.colors.textSecondary,
        modifier = modifier.padding(horizontal = DueNorthLayout.RowInset, vertical = DueNorthLayout.ContentPaddingTop),
    )
}

/**
 * One line of the settings list: a heading over a group of categories, or a category.
 *
 *   HOME AND MUSIC
 *   home screen · modes · music
 *   ───────
 *   LOOK AND FEEL
 *   …
 */
private sealed interface CategoryListEntry {
    val key: String

    data class Heading(val group: SettingsGroup) : CategoryListEntry {
        override val key get() = "group/${group.name}"
    }

    data class Category(val category: SettingsCategory) : CategoryListEntry {
        override val key get() = category.name
    }
}

/** The categories in list order, with a heading wherever the group changes. */
private val CategoryListEntries: List<CategoryListEntry> = SettingsCategory.entries
    .groupBy { it.group }
    .flatMap { (group, categories) -> listOf(CategoryListEntry.Heading(group)) + categories.map(CategoryListEntry::Category) }

/**
 * Draws one [SettingItem] with the matching design-system row.
 * [firstSection]: this is the first line on the screen, so a section heading skips its top space.
 */
@Composable
private fun SettingItemRow(item: SettingItem, modifier: Modifier = Modifier, firstSection: Boolean = true) {
    val haptics = LocalHapticFeedback.current
    when (item) {
        is SettingItem.Toggle -> ToggleRow(
            title = item.title,
            sub = item.sub,
            on = item.on,
            onClick = {
                haptics.tick(turningOn = !item.on)
                item.onFlip()
            },
            modifier = modifier,
        )
        // Access belongs to Android (a permission or a role), so tapping opens the system's
        // own page; the toggle shows what Android says when you come back.
        is SettingItem.Access -> ToggleRow(item.title, item.sub, item.on, onClick = item.onTap, modifier = modifier)
        is SettingItem.Locked -> ToggleRow(item.title, item.sub, on = true, onClick = null, modifier = modifier)
        is SettingItem.Choice -> ChoiceRow(
            label = item.title,
            sub = item.sub,
            words = item.options.map { option ->
                ChoiceWord(option.label, option.selected) {
                    if (!option.selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    option.onPick()
                }
            },
            modifier = modifier,
        )
        is SettingItem.Swatches -> SwatchRow(
            title = item.title,
            detail = item.sub,
            dots = item.options.map { option ->
                // Swatches show the bright shade on both themes: it's the colour itself, not text.
                // Neutral (no colour) is drawn in the text colour.
                SwatchDot(option.label, option.color?.color ?: DueNorthTheme.colors.text, option.selected) {
                    if (!option.selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    option.onPick()
                }
            },
            customStart = item.current?.color ?: DueNorthTheme.colors.accent,
            onCustomChange = { color -> item.onCustom(AccentColor.custom(color)) },
            onCustomDone = { color -> item.onCustomDone(AccentColor.custom(color)) },
            modifier = modifier,
        )
        is SettingItem.Info -> DetailRow(item.title, item.sub, modifier)
        is SettingItem.Action -> DetailRow(item.title, item.sub, modifier, onClick = item.onClick)
        is SettingItem.Expandable -> ExpandableRow(item.title, item.sub, item.lines, modifier)
        is SettingItem.TextEntry -> TextEntryRow(
            title = item.title,
            sub = item.sub,
            value = item.value,
            placeholder = item.placeholder,
            maxLength = item.maxLength,
            onValueChange = item.onChange,
            modifier = modifier,
        )
        // In search results the category name heads each group, so labels aren't shown there.
        is SettingItem.Label -> SettingsSectionHeader(item.title, first = firstSection, modifier = modifier)
        is SettingItem.IconPreview -> IconPreviewRow(item.title, modifier)
        is SettingItem.PickedApp -> PickedAppRow(item, modifier)
        is SettingItem.AddApp -> AddAppRow(item, modifier)
    }
}

/**
 * One of your messengers or pins:  1  [icon] signal      ↑   remove (or unpin)
 * The number is data (its place on home), so it's the one thing in accent.
 */
@Composable
private fun PickedAppRow(item: SettingItem.PickedApp, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.TapTarget)
            .padding(horizontal = DueNorthLayout.RowInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.PickerGap),
    ) {
        // No number for an unordered list (hidden apps): the empty space keeps icons lined up.
        Text(
            item.position?.toString().orEmpty(),
            style = DueNorthTheme.type.status,
            color = colors.accentText,
            modifier = Modifier.width(DueNorthLayout.PickerNumber),
        )
        AppIconView(item.app)
        Text(
            item.title,
            style = DueNorthTheme.type.itemNameSmall,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // The first app has no "up": an empty box keeps the "remove" words lined up.
        Box(Modifier.size(DueNorthLayout.MiniControl), contentAlignment = Alignment.Center) {
            item.onMoveUp?.let { moveUp ->
                Box(
                    Modifier
                        .size(DueNorthLayout.MiniControl)
                        .clickable(onClickLabel = "move ${item.title} up", role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            moveUp()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(DueNorthIcons.ArrowUp, contentDescription = "move ${item.title} up", size = DueNorthLayout.MiniGlyph)
                }
            }
        }
        PickerWord(item.removeWord, colors.textSecondary, onClick = item.onRemove)
    }
}

/** An app you could add:  [icon] telegram      add (or pin) */
@Composable
private fun AddAppRow(item: SettingItem.AddApp, modifier: Modifier = Modifier) {
    val colors = DueNorthTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.CompactRowMinHeight)
            .padding(horizontal = DueNorthLayout.RowInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.PickerGap),
    ) {
        Spacer(Modifier.width(DueNorthLayout.PickerNumber))
        AppIconView(item.app)
        Text(
            item.title,
            style = DueNorthTheme.type.itemNameSmall,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        PickerWord(item.addWord, colors.text, onClick = item.onAdd)
    }
}

/** A small tappable word ("remove", "add") with a full-size tap target. */
@Composable
private fun PickerWord(word: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = DueNorthLayout.MiniControl)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = DueNorthLayout.RowInset),
        contentAlignment = Alignment.Center,
    ) {
        Text(word, style = DueNorthTheme.type.switchWord, color = color)
    }
}

private fun HapticFeedback.tick(turningOn: Boolean) =
    performHapticFeedback(if (turningOn) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

/**
 * Wires the [SettingsActions] rows can trigger to Android: system permission
 * prompts, the notification-access page, and the file picker for backups.
 *
 * `rememberLauncherForActivityResult` is how Compose asks another screen (a
 * permission dialog, the file picker) for an answer and gets a callback.
 */
@Composable
private fun rememberSettingsActions(viewModel: SettingsViewModel): SettingsActions {
    val context = LocalContext.current
    val activity = LocalActivity.current

    // Re-read access whenever we come back (e.g. from the system's notification-access page).
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAccess()
        onPauseOrDispose { }
    }

    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshAccess()
        // Denied twice, Android stops showing the dialog: send them to the app's settings page instead.
        if (!granted && activity?.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) == false) {
            openAppDetails(context)
        }
    }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        uri?.let(viewModel::backupTo)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(viewModel::restoreFrom)
    }
    // The system photo picker: no storage permission, and we only ever see the one photo picked.
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let(viewModel::setBackground)
    }
    // The system's "make due north your home app?" dialog. Whatever the answer, re-read it.
    val homeRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onHomeRoleResult()
    }

    return remember(viewModel, activity) {
        object : SettingsActions {
            override fun update(transform: (LauncherSettings) -> LauncherSettings) = viewModel.update(transform)

            override fun requestNotificationAccess() {
                // Only the user can switch this on or off, on the system's own page.
                startSafely(context, viewModel.notificationAccessIntent())
            }

            override fun requestCalendarAccess() {
                if (viewModel.access.value.calendar) {
                    openAppDetails(context) // turning it off happens in Android settings
                } else {
                    calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                }
            }

            override fun requestDefaultHome() {
                val ask = viewModel.homeRoleRequestIntent()
                when {
                    // Already the home app: tapping "on" goes to where you'd turn it off, like calendar does.
                    viewModel.access.value.defaultHome -> openHomeSettings()
                    ask != null -> homeRole.launch(ask)
                    else -> openHomeSettings()
                }
            }

            override fun chooseHomeApp() = openHomeSettings()

            /** Settings › Default apps › Home app, or the Default apps page if a phone lacks the first. */
            private fun openHomeSettings() {
                if (!startSafely(context, viewModel.homeSettingsIntent())) {
                    startSafely(context, viewModel.defaultAppsIntent())
                }
            }

            override fun backup() = createBackup.launch("due-north-backup.txt")

            override fun restore() = openBackup.launch(arrayOf("text/plain", "application/octet-stream"))

            override fun chooseBackground() =
                pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

            override fun clearBackground() = viewModel.clearBackground()
        }
    }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startSafely(context, intent)
}

/** Opens [intent]; false if this phone has no screen for it. */
private fun startSafely(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    // Some phones lack a settings page; the caller decides what to try next.
    false
}

/** The icons home shows, in the order it shows them: the built-in rows, a pinned app, settings. */
private val PreviewIcons = HomeRow.entries.map { it.icon } + DueNorthIcons.PinnedApp + DueNorthIcons.Settings

/**
 * settings › look › icons preview:
 *
 *   ♪  ☎  ✉  ◎  ◍  ▦  ⌖  ▣  ⚙
 *
 * Every icon reads DueNorthTheme.colors.homeIcon, which the theme animates,
 * so tapping a swatch cross-fades the whole strip (a colour fade is fine
 * under reduce motion, so there's nothing to switch off here). TalkBack
 * reads it as one line, so it doesn't stop on nine unnamed pictures.
 */
@Composable
private fun IconPreviewRow(description: String, modifier: Modifier = Modifier) {
    val tint = DueNorthTheme.colors.homeIcon
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DueNorthLayout.TapTarget)
            .padding(horizontal = DueNorthLayout.RowInset)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.IconGap),
    ) {
        PreviewIcons.forEach { icon -> LineIcon(icon, contentDescription = null, tint = tint) }
    }
}
