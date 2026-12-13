package app.duenorth.launcher.feature.music

import android.content.Context
import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.albumTitle
import app.duenorth.launcher.core.designsystem.components.ContextMenu
import app.duenorth.launcher.core.designsystem.components.ContextMenuItem
import app.duenorth.launcher.core.designsystem.components.SectionLabel
import app.duenorth.launcher.core.designsystem.components.ToggleRow
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.library.Song
import app.duenorth.launcher.data.music.plex.DownloadProgress
import app.duenorth.launcher.data.music.plex.QueueState
import kotlinx.coroutines.delay

/*
 * The downloads manager: what's downloading, what's next, and what couldn't.
 *
 *   active downloads                          ← 40sp
 *   4,674 left · 4.1 mb/s                     ← accent: data
 *   downloading                               ← what the queue is doing (or why it's stopped)
 *   timed out                                 ← why the last try failed, when it did
 *   ( ⏸ pause )  🗑 cancel all                 ← cancel all asks for a second tap; "try now" when stuck
 *   wi-fi only  off                           ← never use mobile data
 *   NOW
 *   [▪] northern lights   42% · 12 of 31 mb   ← hold: cancel
 *   ━━━━━━━━━━━──────────                     ← accent hairline: this song's progress
 *   UP NEXT · 4,673
 *   [▪] the long road     waiting             ← hold: download next, cancel
 *   COULDN'T DOWNLOAD · 2          try again
 *   [▪] old song          not on your server  ← hold: try again, remove from list
 */

@Composable
fun ActiveDownloadsScreen(onOpenNowPlaying: () -> Unit, modifier: Modifier = Modifier) {
    val container = appContainer()
    val context = LocalContext.current
    val downloads = container.plexDownloads
    val plex = container.plex
    val musicPlayer = container.musicPlayer
    val pending by downloads.pending.collectAsStateWithLifecycle()
    val failed by downloads.failed.collectAsStateWithLifecycle()
    val progress by downloads.progress.collectAsStateWithLifecycle()
    val state by downloads.state.collectAsStateWithLifecycle()
    val wifiOnly by downloads.wifiOnly.collectAsStateWithLifecycle()
    val lastError by downloads.lastError.collectAsStateWithLifecycle()
    val plexSongs by plex.songs.collectAsStateWithLifecycle()
    val player by musicPlayer.state.collectAsStateWithLifecycle()
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()
    val menus = rememberMusicMenus()

    // The song downloading now is the queue's first; the rest are up next.
    val queued = remember(pending, plexSongs) { pending.mapNotNull(plex::song) }
    val now = queued.firstOrNull()?.takeIf { state == QueueState.DOWNLOADING || state == QueueState.STARTING }
    val upNext = if (now != null) queued.drop(1) else queued
    val couldNot = remember(failed, plexSongs) { failed.mapNotNull(plex::song) }

    // "cancel all" asks for a second tap within a few seconds, instead of a dialog.
    var confirmCancel by remember { mutableStateOf(false) }
    LaunchedEffect(confirmCancel) {
        if (confirmCancel) {
            delay(CONFIRM_MS)
            confirmCancel = false
        }
    }

    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = DueNorthLayout.RowInset).entrance(entrance, 0)) {
                    Text("active downloads", style = type.albumTitle, color = colors.text, modifier = Modifier.semantics { heading() })
                    Text(
                        listOfNotNull(
                            if (pending.isEmpty()) "nothing downloading" else "${"%,d".format(pending.size)} left",
                            progress?.bytesPerSec?.takeIf { it > 0 && state == QueueState.DOWNLOADING }?.let { speedText(context, it) },
                        ).joinToString(" · "),
                        style = type.status.tabular(),
                        color = colors.accentText,
                    )
                    if (pending.isNotEmpty()) {
                        Text(stateText(state, wifiOnly), style = type.status, color = colors.textSecondary)
                        // Why the last try failed, in a few words ("timed out", "server said 401").
                        if (state == QueueState.NO_SERVER || state == QueueState.NO_NETWORK) {
                            lastError?.let { Text(it, style = type.status, color = colors.textSecondary) }
                        }
                    }
                }
            }
            if (pending.isNotEmpty() || couldNot.isNotEmpty()) {
                item(key = "actions") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = MusicLayout.ActionRowPaddingCompact).entrance(entrance, 1),
                        horizontalArrangement = Arrangement.spacedBy(MusicLayout.ActionRowGap),
                    ) {
                        if (state == QueueState.NO_SERVER || state == QueueState.NO_NETWORK) {
                            ActionWord("try now", MusicIcons.Download, onClick = downloads::tryNow)
                        }
                        if (pending.isNotEmpty()) {
                            if (state == QueueState.PAUSED) {
                                ActionWord("resume", DueNorthIcons.Play, ringed = true, onClick = downloads::resumeAll)
                            } else {
                                ActionWord("pause", DueNorthIcons.Pause, ringed = true, onClick = downloads::pause)
                            }
                        }
                        ActionWord(if (confirmCancel) "tap again to cancel" else "cancel all", MusicIcons.Trash, onClick = {
                            if (confirmCancel) {
                                confirmCancel = false
                                downloads.cancelAll()
                            } else {
                                confirmCancel = true
                            }
                        })
                    }
                }
                item(key = "wifi") {
                    ToggleRow(
                        title = "wi-fi only",
                        sub = if (wifiOnly) "downloads wait for wi-fi. mobile data is never used." else "downloads use any connection, mobile data too",
                        on = wifiOnly,
                        onClick = { downloads.setWifiOnly(!wifiOnly) },
                        modifier = Modifier.padding(vertical = MusicLayout.OfflineBlockPaddingY).entrance(entrance, 2),
                    )
                }
            }
            if (now != null) {
                item(key = "now-label") { SectionLabel("now") }
                item(key = "now-${now.id}") {
                    Box(Modifier.animateItem()) {
                        NowDownloadingRow(now, progress?.takeIf { it.songId == now.id }, onLongClick = { menus.openFor = "n-${now.id}" })
                        if (menus.openFor == "n-${now.id}") {
                            ContextMenu(now.title.lowercase(), listOf(ContextMenuItem("cancel download") { downloads.cancel(listOf(now.id)) }), menus::close)
                        }
                    }
                }
            }
            if (upNext.isNotEmpty()) {
                item(key = "next-label") { SectionLabel("up next · ${"%,d".format(upNext.size)}") }
                itemsIndexed(upNext, key = { _, s -> "q-${s.id}" }) { i, song ->
                    Box(Modifier.animateItem()) {
                        SongRow(
                            song = song,
                            isCurrent = false,
                            showArt = true,
                            detail = "${song.artist.lowercase()} · waiting",
                            onClick = { menus.openFor = "q-${song.id}" },
                            onLongClick = { menus.openFor = "q-${song.id}" },
                            modifier = Modifier.entrance(entrance, 4 + i),
                        )
                        if (menus.openFor == "q-${song.id}") {
                            ContextMenu(
                                song.title.lowercase(),
                                listOf(
                                    ContextMenuItem("download next") { downloads.downloadNext(listOf(song.id)) },
                                    ContextMenuItem("cancel download") { downloads.cancel(listOf(song.id)) },
                                ),
                                menus::close,
                            )
                        }
                    }
                }
            }
            if (couldNot.isNotEmpty()) {
                item(key = "failed-label") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("couldn't download · ${couldNot.size}", Modifier.weight(1f))
                        ActionWord("try again", MusicIcons.Download, onClick = { downloads.retry(failed) })
                    }
                }
                itemsIndexed(couldNot, key = { _, s -> "f-${s.id}" }) { i, song ->
                    Box(Modifier.animateItem()) {
                        SongRow(
                            song = song,
                            isCurrent = false,
                            showArt = true,
                            detail = "not on your server any more",
                            onClick = { menus.openFor = "f-${song.id}" },
                            onLongClick = { menus.openFor = "f-${song.id}" },
                            modifier = Modifier.entrance(entrance, 4 + upNext.size + i),
                        )
                        if (menus.openFor == "f-${song.id}") {
                            ContextMenu(
                                song.title.lowercase(),
                                listOf(
                                    ContextMenuItem("try again") { downloads.retry(listOf(song.id)) },
                                    ContextMenuItem("remove from list") { downloads.cancel(listOf(song.id)) },
                                ),
                                menus::close,
                            )
                        }
                    }
                }
            }
            if (pending.isEmpty() && couldNot.isEmpty()) {
                item(key = "empty") {
                    MusicMessage("nothing downloading. hold a plex album, song or playlist and pick download for offline.")
                }
            }
        }
        MiniPlayer(player, onOpenNowPlaying, musicPlayer::togglePlayPause, Modifier.padding(horizontal = DueNorthLayout.ContentPadding))
    }
}

/** The song coming in now, with a hairline that fills as it downloads. */
@Composable
private fun NowDownloadingRow(song: Song, progress: DownloadProgress?, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val colors = DueNorthTheme.colors
    val fullMotion = DueNorthTheme.motion.fullMotion
    // Glide between progress reports; with reduce motion, jump straight there.
    val fraction by animateFloatAsState(
        targetValue = progress?.fraction ?: 0f,
        animationSpec = if (fullMotion) tween(DueNorthMotion.SWITCH_MS) else snap(),
        label = "download progress",
    )
    SongRow(
        song = song,
        isCurrent = false,
        showArt = true,
        detail = progressText(context, progress),
        onClick = onLongClick,
        onLongClick = onLongClick,
        modifier = Modifier.drawBehind {
            val stroke = MusicLayout.ProgressHairline.toPx()
            val y = size.height - stroke / 2
            val inset = DueNorthLayout.RowInset.toPx()
            drawLine(colors.text.copy(alpha = MusicLayout.FaintAlpha), Offset(inset, y), Offset(size.width - inset, y), stroke)
            drawLine(colors.accent, Offset(inset, y), Offset(inset + (size.width - 2 * inset) * fraction, y), stroke)
        },
    )
}

/** "42% · 12 of 31 mb", or "starting…" before the first bytes. */
private fun progressText(context: Context, progress: DownloadProgress?): String {
    if (progress == null) return "starting…"
    val done = Formatter.formatShortFileSize(context, progress.bytes).lowercase()
    val fraction = progress.fraction ?: return "$done so far"
    val total = Formatter.formatShortFileSize(context, progress.totalBytes).lowercase()
    return "${(fraction * 100).toInt()}% · $done of $total"
}

private fun speedText(context: Context, bytesPerSec: Long) = Formatter.formatShortFileSize(context, bytesPerSec).lowercase() + "/s"

/** What the queue is doing, in words. Shared with the downloads page's summary row. */
internal fun stateText(state: QueueState, wifiOnly: Boolean): String = when (state) {
    QueueState.IDLE -> "nothing downloading"
    QueueState.DOWNLOADING -> "downloading"
    QueueState.STARTING -> "starting…"
    QueueState.PAUSED -> "paused"
    QueueState.OFFLINE_MODE -> "paused while offline mode is on"
    QueueState.NO_NETWORK -> if (wifiOnly) "waiting for wi-fi" else "waiting for a connection"
    QueueState.STORAGE_FULL -> "paused · phone storage is nearly full"
    QueueState.LIMIT_REACHED -> "paused · download space limit reached (settings › music)"
    QueueState.NO_SERVER -> "can't reach your server · trying again soon"
}

private const val CONFIRM_MS = 3_000L
