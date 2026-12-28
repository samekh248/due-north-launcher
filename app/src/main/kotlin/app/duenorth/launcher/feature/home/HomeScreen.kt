package app.duenorth.launcher.feature.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CallLog
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.RowDecode
import app.duenorth.launcher.core.designsystem.SwipeDirection
import app.duenorth.launcher.core.designsystem.components.ContextMenu
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.rememberDecodeClock
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.core.designsystem.swipeToNavigate
import app.duenorth.launcher.core.util.LaunchBounds
import app.duenorth.launcher.core.util.clipRevealOptions
import app.duenorth.launcher.core.util.toAndroidRect
import app.duenorth.launcher.core.util.trackLaunchBounds
import app.duenorth.launcher.data.apps.AppsRepository
import app.duenorth.launcher.data.apps.DefaultAppResolver
import app.duenorth.launcher.data.apps.DefaultAppResolver.Job
import app.duenorth.launcher.data.apps.LaunchableApp
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.SavedList
import app.duenorth.launcher.feature.appmenu.AppContextMenu
import app.duenorth.launcher.feature.timer.TimerWidget

@Composable
fun HomeScreen(
    settings: LauncherSettings,
    onOpenMusic: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Swiping left anywhere on home: the same as tapping the arrow (see SwipeToNavigate.kt). */
    onSwipeToAllApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val container = appContainer()
    val viewModel: HomeViewModel = viewModel {
        HomeViewModel(
            container.deviceStatus,
            container.calendar,
            container.notificationStatus,
            container.nowPlaying,
            container.settingsRepository.settings,
        )
    }
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val hasMissedCalls by viewModel.hasMissedCalls.collectAsStateWithLifecycle()
    val playing by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val messengerStatuses by viewModel.messengerStatuses.collectAsStateWithLifecycle()
    val appNotifications by viewModel.notificationsByApp.collectAsStateWithLifecycle()

    // Your messengers from settings › home › messaging apps, in order, that are still installed.
    val installed by container.appsRepository.apps.collectAsStateWithLifecycle()
    val messengers = remember(settings.messagingApps, installed) {
        SavedList.resolve(settings.messagingApps, installed.orEmpty()) { it.settingsKey }
    }
    // The built-in rows you've left on (settings › home › rows on home)…
    val rows = remember(settings.mode) { HomeRow.visible(settings) }
    // …and your pinned apps (settings › home › pinned apps), still installed, in order.
    val pinned = remember(settings.pinnedApps, installed) {
        SavedList.resolve(settings.pinnedApps, installed.orEmpty()) { it.settingsKey }
    }
    // Option A ("unfold in place"): with 2+ messengers, tapping messages unfolds them under it.
    // rememberSaveable keeps it open across a rotation; it folds away when you leave home.
    var messagesOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(messengers.size) { if (messengers.size < 2) messagesOpen = false }
    val listState = rememberLazyListState()

    // The music row grows art and controls while something plays. If you pause
    // from the row itself, they stay, so the play button is still under your thumb.
    var keepPlayerAfterPause by remember { mutableStateOf(false) }
    LaunchedEffect(playing == null) { if (playing == null) keepPlayerAfterPause = false }
    val showPlayer = settings.musicOnHome && playing.let { it != null && (it.isPlaying || keepPlayerAfterPause) }

    // Each time home comes to the front, re-check default apps and permissions.
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        // Coming back from a messenger, home should look like home again.
        onPauseOrDispose { messagesOpen = false }
    }
    // The back gesture folds the messengers away first.
    BackHandler(enabled = messagesOpen) { messagesOpen = false }

    // A long list of messengers can push the row off screen: scroll so messages sits at the top.
    // (When everything fits, there's nothing to scroll and this does nothing.)
    val messagesIndex = rows.indexOf(HomeRow.Messages)
    LaunchedEffect(messagesOpen) {
        if (messagesOpen) listState.animateScrollToItem(messagesIndex)
    }

    // While the messengers are unfolded, the other rows step back so the choice stands out.
    val fullMotion = DueNorthTheme.motion.fullMotion
    val othersAlpha by animateFloatAsState(
        targetValue = if (messagesOpen) DueNorthMotion.STEPPED_BACK_ALPHA else 1f,
        animationSpec = tween(if (fullMotion) DueNorthMotion.ARROW_ROTATE_MS else DueNorthMotion.CROSSFADE_MS),
        label = "othersAlpha",
    )

    // The row whose press-and-hold menu is open (by its list key), or null.
    var menuFor by remember { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current

    val entrance = rememberEntrance()
    // settings › look › matrix text: the rows' words arrive as alien symbols. Null while it's off.
    val decodeClock = rememberDecodeClock(enabled = settings.matrixText)
    fun decodeRow(index: Int) = decodeClock?.let { RowDecode(it, index) }
    // settings › look › icons. The theme cross-fades it when you pick a new one.
    val homeIcon = DueNorthTheme.colors.homeIcon
    LazyColumn(
        state = listState,
        // fillMaxSize matters: a LazyColumn otherwise shrinks to fit its rows,
        // and Arrangement.Bottom has no empty space to push them down into.
        modifier = modifier.fillMaxSize().swipeToNavigate(SwipeDirection.Left, onSwipeToAllApps),
        // Home's rows always sit at the bottom of the screen, within thumb reach,
        // ending on the same line as settings'. (If they outgrow the screen, it scrolls.)
        verticalArrangement = Arrangement.Bottom,
        contentPadding = PaddingValues(
            start = DueNorthLayout.ContentPadding,
            end = DueNorthLayout.ContentPadding,
            top = DueNorthLayout.ContentPaddingTop,
            bottom = DueNorthLayout.ContentPaddingBottom,
        ),
    ) {
        rows.forEachIndexed { index, pin ->
            // animateItem (below) lets a row you switch back on fade in, and the rest slide aside.
            item(key = pin.name) {
                val bounds = remember { LaunchBounds() }
                val unfolds = pin == HomeRow.Messages && messengers.size >= 2
                // A Box so the press-and-hold menu (a popup) can anchor to this row.
                Box(
                    Modifier
                        .animateItem(placementSpec = if (fullMotion) tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo) else null)
                        .entrance(entrance, index)
                        .graphicsLayer { alpha = if (pin == HomeRow.Messages) 1f else othersAlpha }
                        .trackLaunchBounds(bounds),
                ) {
                    // The workout timer is a live widget, not an app (feature/timer/TimerWidget.kt).
                    if (pin == HomeRow.Timer) {
                        TimerWidget(
                            iconTint = homeIcon,
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuFor = pin.name
                            },
                            decode = decodeRow(index),
                        )
                    } else ListRow(
                        name = pin.label,
                        icon = pin.icon,
                        iconTint = homeIcon,
                        status = visibleStatus(pin, statuses[pin], settings),
                        decode = decodeRow(index),
                        onClick = {
                            when {
                                // A tap on another row while messengers are open just folds them away.
                                messagesOpen && pin != HomeRow.Messages -> messagesOpen = false
                                // While the player shows (music playing), straight to now playing.
                                pin == HomeRow.Music && showPlayer -> onOpenNowPlaying()
                                pin == HomeRow.Music -> onOpenMusic()
                                unfolds -> messagesOpen = !messagesOpen
                                // Exactly one messenger picked: open it, no questions asked.
                                pin == HomeRow.Messages && messengers.size == 1 ->
                                    launchApp(context, container.appsRepository, view, bounds, messengers.first())
                                else -> openDefaultApp(context, view, bounds, pin, hasMissedCalls)
                            }
                        },
                        onClickLabel = when {
                            !unfolds -> null
                            messagesOpen -> "fold messaging apps"
                            else -> "show messaging apps"
                        },
                        // Rows you can switch off get a menu with "hide from home" (in everyday, phone and messages can't be hidden).
                        onLongClick = if (pin.lockedIn(settings.mode)) {
                            null
                        } else {
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuFor = pin.name
                            }
                        },
                        onLongClickLabel = if (pin.lockedIn(settings.mode)) null else "more options",
                        leading = if (pin == HomeRow.Music) {
                            { MusicRowLeading(showPlayer, isPlaying = playing?.isPlaying == true) }
                        } else {
                            null
                        },
                        // The chevron sits right after the word "messages", so it reads as part of the name.
                        nameTrailing = if (unfolds) {
                            { UnfoldChevron(open = messagesOpen) }
                        } else {
                            null
                        },
                        trailing = when {
                            pin == HomeRow.Music -> {
                                {
                                    MusicRowControls(
                                        showPlayer = showPlayer,
                                        isPlaying = playing?.isPlaying == true,
                                        onPrevious = viewModel::skipPrevious,
                                        onPlayPause = {
                                            keepPlayerAfterPause = true
                                            viewModel.togglePlayPause()
                                        },
                                        onNext = viewModel::skipNext,
                                    )
                                }
                            }
                            else -> null
                        },
                    )
                    if (menuFor == pin.name) {
                        ContextMenu(
                            title = pin.label,
                            items = listOf(
                                ContextMenuItem("hide from home") {
                                    container.settingsRepository.update { s -> s.editMode(settings.activeModeId) { it.toggleHomeRow(pin) } }
                                },
                            ),
                            onDismiss = { menuFor = null },
                        )
                    }
                }
            }
            // Option A: the messengers unfold right under messages, one list item each,
            // so a long list scrolls like the rest of home. animateItem fades them in
            // and slides the rows above out of the way (fade only, with reduce motion).
            if (pin == HomeRow.Messages && messagesOpen) {
                itemsIndexed(messengers, key = { _, app -> "messenger/${app.key}" }) { i, app ->
                    val bounds = remember { LaunchBounds() }
                    MessengerRow(
                        app = app,
                        status = messengerStatuses[app.componentName.packageName].takeIf { settings.showStatusLines },
                        onClick = { launchApp(context, container.appsRepository, view, bounds, app) },
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = tween(
                                    DueNorthMotion.ROW_RISE_MS,
                                    delayMillis = if (fullMotion) minOf(i, DueNorthMotion.ROW_STAGGER_MAX_INDEX) * DueNorthMotion.ROW_STAGGER_MS else 0,
                                ),
                                placementSpec = if (fullMotion) tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo) else null,
                                fadeOutSpec = tween(DueNorthMotion.FADE_OUT_MS),
                            )
                            .trackLaunchBounds(bounds),
                    )
                }
            }
        }
        // Your pinned apps: real installed apps, each with its own row, above settings.
        // They all share one outlined line icon (four boxes), not the app's own icon,
        // so they sit quietly beside the built-in rows. The name says which app it is.
        itemsIndexed(pinned, key = { _, app -> "pinned/${app.key}" }) { i, app ->
            val bounds = remember { LaunchBounds() }
            val menuKey = "pinned/${app.key}"
            Box(
                Modifier
                    .animateItem(placementSpec = if (fullMotion) tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo) else null)
                    .entrance(entrance, rows.size + i)
                    .graphicsLayer { alpha = othersAlpha }
                    .trackLaunchBounds(bounds),
            ) {
                ListRow(
                    name = app.label.lowercase(),
                    status = HomeStatusText.pinnedApp(appNotifications[app.componentName.packageName])
                        .takeIf { settings.showStatusLines },
                    onClick = {
                        if (messagesOpen) messagesOpen = false else launchApp(context, container.appsRepository, view, bounds, app)
                    },
                    onClickLabel = "open ${app.label.lowercase()}",
                    icon = DueNorthIcons.PinnedApp,
                    decode = decodeRow(rows.size + i),
                    iconTint = homeIcon,
                    // The same app menu as in all apps: unpin, quick access, app info.
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuFor = menuKey
                    },
                    onLongClickLabel = "more options",
                )
                if (menuFor == menuKey) AppContextMenu(app, onDismiss = { menuFor = null })
            }
        }
        // Settings lives in quick access (hold the arrow) and in all apps. Only when
        // quick access is switched off does it come back as home's last row, so
        // there's always a way back to settings from home.
        if (!settings.arrowShortcutsOn) {
            item(key = "settings") {
                ListRow(
                    name = "settings",
                    icon = DueNorthIcons.Settings,
                    decode = decodeRow(rows.size + pinned.size),
                    iconTint = homeIcon,
                    onClick = { if (messagesOpen) messagesOpen = false else onOpenSettings() },
                    modifier = Modifier
                        .animateItem(placementSpec = if (fullMotion) tween(DueNorthMotion.ARROW_ROTATE_MS, easing = DueNorthMotion.EaseOutExpo) else null)
                        .entrance(entrance, rows.size + pinned.size)
                        .graphicsLayer { alpha = othersAlpha },
                )
            }
        }
    }
}

/** Applies settings › home › status lines and settings › music › now playing on home. */
private fun visibleStatus(item: HomeRow, status: String?, settings: LauncherSettings): String? = when {
    !settings.showStatusLines -> null
    item == HomeRow.Music && !settings.musicOnHome -> null
    else -> status
}

/**
 * Builds an "open the default X app" intent. No hard-coded package names, no
 * permissions. Rows that name an app (browser, maps…) ask DefaultAppResolver,
 * so the app that opens is always the one the status line names.
 */
private fun intentFor(context: Context, item: HomeRow, hasMissedCalls: Boolean): Intent {
    val defaults = DefaultAppResolver(context)
    return when (item) {
        // With missed calls waiting, jump straight to the call log in the user's dialer.
        HomeRow.Phone -> if (hasMissedCalls) {
            Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE)
        } else {
            Intent(Intent.ACTION_DIAL)
        }
        HomeRow.Camera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        HomeRow.Messages -> defaults.launchIntentFor(Job.Messaging)
        HomeRow.Browser -> defaults.launchIntentFor(Job.Browser)
        HomeRow.Calendar -> defaults.launchIntentFor(Job.Calendar)
        HomeRow.Maps -> defaults.launchIntentFor(Job.Maps)
        HomeRow.Music -> defaults.launchIntentFor(Job.Music)
        // Never used: the timer row opens our own timer. Here only so every row has an answer.
        HomeRow.Timer -> Intent(AlarmClock.ACTION_SHOW_TIMERS)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** Opens one of your messengers, growing its window out of the tapped row. */
private fun launchApp(context: Context, apps: AppsRepository, view: View, bounds: LaunchBounds, app: LaunchableApp) {
    if (!apps.launch(app, bounds.toAndroidRect(), clipRevealOptions(view, bounds))) {
        Toast.makeText(context, "${app.label.lowercase()} isn't installed any more", Toast.LENGTH_SHORT).show()
    }
}

/** Opens the app, growing its window out of the tapped row. */
private fun openDefaultApp(context: Context, view: View, bounds: LaunchBounds, item: HomeRow, hasMissedCalls: Boolean) {
    val options = clipRevealOptions(view, bounds)
    try {
        context.startActivity(intentFor(context, item, hasMissedCalls), options)
    } catch (_: ActivityNotFoundException) {
        if (item == HomeRow.Phone && hasMissedCalls) {
            // Some dialers don't handle the call-log intent: fall back to the keypad.
            openDefaultApp(context, view, bounds, item, hasMissedCalls = false)
        } else {
            Toast.makeText(context, "no ${item.label} app installed", Toast.LENGTH_SHORT).show()
        }
    }
}
