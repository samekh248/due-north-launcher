package app.duenorth.launcher.feature.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CallLog
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.core.util.LaunchBounds
import app.duenorth.launcher.core.util.clipRevealOptions
import app.duenorth.launcher.core.util.trackLaunchBounds
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.music.rememberNowPlayingArt

/**
 * The pinned rows on home (R7 mockup order). Each opens the user's *default*
 * app for that job (whatever dialer, camera, browser… they've chosen), so
 * Due North never needs to know package names.
 */
enum class PinnedItem(val label: String, val icon: ImageVector) {
    Music("music", DueNorthIcons.Music),
    Phone("phone", DueNorthIcons.Phone),
    Messages("messages", DueNorthIcons.Messages),
    Camera("camera", DueNorthIcons.Camera),
    Browser("browser", DueNorthIcons.Browser),
    Calendar("calendar", DueNorthIcons.Calendar),
    Maps("maps", DueNorthIcons.Maps),
}

@Composable
fun HomeScreen(
    settings: LauncherSettings,
    onOpenMusic: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val container = appContainer()
    val viewModel: HomeViewModel = viewModel {
        HomeViewModel(container.deviceStatus, container.calendar, container.notificationStatus, container.nowPlaying)
    }
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val hasMissedCalls by viewModel.hasMissedCalls.collectAsStateWithLifecycle()
    val playing by viewModel.nowPlaying.collectAsStateWithLifecycle()

    // The music row grows art and controls while something plays. If you pause
    // from the row itself, they stay, so the play button is still under your thumb.
    var keepPlayerAfterPause by remember { mutableStateOf(false) }
    LaunchedEffect(playing == null) { if (playing == null) keepPlayerAfterPause = false }
    val showPlayer = settings.musicOnHome && playing.let { it != null && (it.isPlaying || keepPlayerAfterPause) }
    val art = rememberNowPlayingArt(
        playing.takeIf { showPlayer },
        with(LocalDensity.current) { DueNorthLayout.HomeArt.roundToPx() },
    )

    // Each time home comes to the front, re-check default apps and permissions.
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    val entrance = rememberEntrance()
    LazyColumn(
        // fillMaxSize matters: a LazyColumn otherwise shrinks to fit its rows,
        // and Arrangement.Bottom has no empty space to push them down into.
        modifier = modifier.fillMaxSize(),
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
        itemsIndexed(PinnedItem.entries, key = { _, item -> item.name }) { index, item ->
            val bounds = remember { LaunchBounds() }
            ListRow(
                name = item.label,
                icon = item.icon,
                status = visibleStatus(item, statuses[item], settings),
                onClick = {
                    if (item == PinnedItem.Music) {
                        onOpenMusic()
                    } else {
                        openDefaultApp(context, view, bounds, item, hasMissedCalls)
                    }
                },
                modifier = Modifier.entrance(entrance, index).trackLaunchBounds(bounds),
                leading = if (item == PinnedItem.Music) {
                    { MusicRowLeading(showPlayer, art) }
                } else {
                    null
                },
                trailing = if (item == PinnedItem.Music) {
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
                } else {
                    null
                },
            )
        }
        // Settings is always the last row (it isn't a pin: it opens our own screen).
        item(key = "settings") {
            ListRow(
                name = "settings",
                icon = DueNorthIcons.Settings,
                onClick = onOpenSettings,
                modifier = Modifier.entrance(entrance, PinnedItem.entries.size),
            )
        }
    }
}

/** Applies settings › home › status lines and settings › music › now playing on home. */
private fun visibleStatus(item: PinnedItem, status: String?, settings: LauncherSettings): String? = when {
    !settings.showStatusLines -> null
    item == PinnedItem.Music && !settings.musicOnHome -> null
    else -> status
}

/** Builds an "open the default X app" intent. No package names, no permissions. */
private fun intentFor(item: PinnedItem, hasMissedCalls: Boolean): Intent = when (item) {
    // With missed calls waiting, jump straight to the call log in the user's dialer.
    PinnedItem.Phone -> if (hasMissedCalls) {
        Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE)
    } else {
        Intent(Intent.ACTION_DIAL)
    }
    PinnedItem.Camera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    PinnedItem.Messages -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
    PinnedItem.Browser -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
    PinnedItem.Calendar -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
    PinnedItem.Maps -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)
    PinnedItem.Music -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
}.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** Opens the app, growing its window out of the tapped row. */
private fun openDefaultApp(context: Context, view: View, bounds: LaunchBounds, item: PinnedItem, hasMissedCalls: Boolean) {
    val options = clipRevealOptions(view, bounds)
    try {
        context.startActivity(intentFor(item, hasMissedCalls), options)
    } catch (_: ActivityNotFoundException) {
        if (item == PinnedItem.Phone && hasMissedCalls) {
            // Some dialers don't handle the call-log intent: fall back to the keypad.
            openDefaultApp(context, view, bounds, item, hasMissedCalls = false)
        } else {
            Toast.makeText(context, "no ${item.label} app installed", Toast.LENGTH_SHORT).show()
        }
    }
}
