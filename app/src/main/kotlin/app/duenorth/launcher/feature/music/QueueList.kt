package app.duenorth.launcher.feature.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.playback.QueueEntry
import kotlin.math.roundToInt

/**
 * Up next: what plays after this song. Now playing's middle pivot.
 *
 *   UP NEXT · 10 SONGS            clear
 *   [▪] gravel and gold           ═      ← drag ═ to reorder
 *   [▪] the long road             ═      ← press and hold a row to remove it
 *
 * Every change is optimistic: the list updates the moment you let go.
 */
@Composable
fun QueueList(modifier: Modifier = Modifier) {
    val player = appContainer().musicPlayer
    val state by player.state.collectAsStateWithLifecycle()
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()

    if (state.current == null) {
        MusicMessage("nothing queued. play an album or a song and it shows up here.", modifier)
        return
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = listPadding()) {
        item(key = "label") {
            Row(
                Modifier.fillMaxWidth().padding(start = DueNorthLayout.RowInset).entrance(entrance, 0),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "UP NEXT · ${state.upNext.size} ${if (state.upNext.size == 1) "SONG" else "SONGS"} · HOLD TO REMOVE",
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
                modifier = Modifier.animateItem().entrance(entrance, 1 + i),
            )
        }
    }
}

/**
 * One queued song. Gestures:
 *  • tap → plays it now
 *  • press and hold → removed (the rows below close the gap)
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
    var dragY by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val rowHeightPx = with(LocalDensity.current) { MusicLayout.QueueRowHeight.toPx() }

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MusicLayout.QueueRowHeight)
            .graphicsLayer {
                translationY = dragY
                if (dragging) shadowElevation = 12f
            }
            // Press and hold to remove. (Not a sideways swipe: up next sits between two
            // pivots, so a sideways swipe moves to the next pivot instead.)
            .combinedClickable(
                onClickLabel = "play now",
                role = Role.Button,
                onLongClickLabel = "remove from the queue",
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRemove()
                },
                onClick = onPlay,
            )
            .semantics {
                customActions = buildList {
                    add(CustomAccessibilityAction("remove") { onRemove(); true })
                    if (canReorder && entry.index > firstIndex) add(CustomAccessibilityAction("move up") { onMove(entry.index - 1); true })
                    if (canReorder && entry.index < lastIndex) add(CustomAccessibilityAction("move down") { onMove(entry.index + 1); true })
                }
            }
            .padding(start = DueNorthLayout.RowInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MusicLayout.ArtTextGap),
    ) {
        AlbumArt(entry.song.artworkKey, entry.song.album, Modifier.size(MusicLayout.ArtTiny), rounded = false)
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
