package app.duenorth.launcher.feature.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.playback.QueueEntry
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Up next: what plays after this song.
 *
 *   [art] northern lights                ← now, tap for now playing
 *         playing · 1:32 / 4:05
 *   UP NEXT · 10 SONGS            clear
 *   gravel and gold               ═      ← drag ═ to reorder
 *   the long road                 ═      ← swipe a row away to remove it
 *
 * Every change is optimistic: the list updates the moment you let go.
 */
@Composable
fun QueueScreen(onOpenNowPlaying: () -> Unit, modifier: Modifier = Modifier) {
    val player = appContainer().musicPlayer
    val state by player.state.collectAsStateWithLifecycle()
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()
    val current = state.current

    if (current == null) {
        MusicMessage("nothing queued. play an album or a song and it shows up here.", modifier)
        return
    }

    val position by rememberLivePosition(state, smooth = false)
    LazyColumn(modifier.fillMaxSize(), contentPadding = listPadding()) {
        item(key = "now") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "open now playing", role = Role.Button, onClick = onOpenNowPlaying)
                    .padding(horizontal = DueNorthLayout.RowInset, vertical = MusicLayout.StripPaddingY)
                    .entrance(entrance, 0),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MusicLayout.ArtTextGap),
            ) {
                AlbumArt(current.artworkKey, current.album, Modifier.size(MusicLayout.QueueHeaderArt))
                Column {
                    Text(current.title.lowercase(), style = type.itemNameSmall, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(miniStatus(state, position), style = type.status.tabular(), color = colors.accentText)
                }
            }
        }
        item(key = "label") {
            Row(
                Modifier.fillMaxWidth().padding(start = DueNorthLayout.RowInset, top = MusicLayout.ActionRowPadding).entrance(entrance, 1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "UP NEXT · ${state.upNext.size} ${if (state.upNext.size == 1) "SONG" else "SONGS"}",
                    style = type.label,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (state.upNext.isNotEmpty()) {
                    Text(
                        "clear",
                        style = type.status,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .heightIn(min = MusicLayout.SmallTapHeight)
                            .clickable(onClickLabel = "clear the queue", role = Role.Button, onClick = player::clearUpNext)
                            .padding(horizontal = MusicLayout.SmallTapPaddingX, vertical = MusicLayout.SmallTapPaddingY),
                    )
                }
            }
        }
        if (state.shuffle && state.upNext.size > 1) {
            item(key = "shuffle-hint") {
                Text(
                    "shuffle is on: the order is random. turn it off to reorder.",
                    style = type.status,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(start = DueNorthLayout.RowInset, bottom = MusicLayout.StripPaddingY),
                )
            }
        }
        itemsIndexed(state.upNext, key = { _, entry -> "${entry.index}-${entry.song.id}" }) { i, entry ->
            QueueRow(
                entry = entry,
                canReorder = !state.shuffle,
                firstIndex = state.upNext.first().index,
                lastIndex = state.upNext.last().index,
                onPlay = { player.jumpTo(entry.index) },
                onRemove = { player.removeFromQueue(entry.index) },
                onMove = { to -> player.moveInQueue(entry.index, to) },
                modifier = Modifier.animateItem().entrance(entrance, 2 + i),
            )
        }
    }
}

/**
 * One queued song. Two gestures:
 *  • swipe the row sideways past 40% of its width → removed
 *  • drag the ═ handle up or down → moves that many rows
 * TalkBack users get "move up", "move down" and "remove" actions instead.
 */
@Composable
private fun QueueRow(
    entry: QueueEntry,
    canReorder: Boolean,
    firstIndex: Int,
    lastIndex: Int,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier,
) {
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val swipe = remember { Animatable(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val rowHeightPx = with(LocalDensity.current) { MusicLayout.QueueRowHeight.toPx() }

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MusicLayout.QueueRowHeight)
            .graphicsLayer {
                translationX = swipe.value
                translationY = dragY
                alpha = 1f - (abs(swipe.value) / size.width).coerceIn(0f, 0.7f)
                if (dragging) shadowElevation = 12f
            }
            .pointerInput(entry.index) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(swipe.value) > size.width * MusicLayout.SwipeRemoveFraction) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                swipe.animateTo(if (swipe.value > 0) size.width.toFloat() else -size.width.toFloat(), tween(DueNorthMotion.FADE_OUT_MS))
                                onRemove()
                            } else {
                                swipe.animateTo(0f, tween(DueNorthMotion.ROW_RISE_MS, easing = DueNorthMotion.EaseOutExpo))
                            }
                        }
                    },
                    onDragCancel = { scope.launch { swipe.animateTo(0f) } },
                ) { change, dx ->
                    change.consume()
                    scope.launch { swipe.snapTo(swipe.value + dx) }
                }
            }
            .clickable(onClickLabel = "play now", role = Role.Button, onClick = onPlay)
            .semantics {
                customActions = buildList {
                    add(CustomAccessibilityAction("remove") { onRemove(); true })
                    if (canReorder && entry.index > firstIndex) add(CustomAccessibilityAction("move up") { onMove(entry.index - 1); true })
                    if (canReorder && entry.index < lastIndex) add(CustomAccessibilityAction("move down") { onMove(entry.index + 1); true })
                }
            }
            .padding(start = DueNorthLayout.RowInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(entry.song.title.lowercase(), style = type.itemNameSmall, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.song.artist.lowercase(), style = type.status, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (canReorder) {
            Box(
                Modifier
                    .size(DueNorthLayout.TapTarget)
                    .pointerInput(entry.index) {
                        detectDragGestures(
                            onDragStart = {
                                dragging = true
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            },
                            onDragEnd = {
                                val steps = (dragY / rowHeightPx).roundToInt()
                                val target = (entry.index + steps).coerceIn(firstIndex, lastIndex)
                                dragging = false
                                dragY = 0f
                                if (target != entry.index) onMove(target)
                            },
                            onDragCancel = {
                                dragging = false
                                dragY = 0f
                            },
                        ) { change, amount ->
                            change.consume()
                            dragY += amount.y
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(MusicIcons.Grip, contentDescription = null, size = MusicLayout.GripGlyph, tint = colors.textSecondary)
            }
        }
    }
}
