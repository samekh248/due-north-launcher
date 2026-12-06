package app.duenorth.launcher.feature.nowplaying

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxSize
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.LineIcon
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.status.NowPlaying

/**
 * Minimal now playing: what's playing in any music app, with previous /
 * play-pause / next. Play-pause flips instantly (optimistic) and the app
 * confirms a moment later.
 *
 * The full music player (library, album art, queue) is step 4.
 */
@Composable
fun NowPlayingScreen(modifier: Modifier = Modifier) {
    val container = appContainer()
    val repository = container.nowPlaying
    val playing by repository.nowPlaying.collectAsStateWithLifecycle()
    val accessOn by container.notificationStatus.connected.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val entrance = rememberEntrance()

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset, vertical = DueNorthLayout.ContentPaddingTop),
        // One-handed: the song and its controls sit at the bottom, within thumb reach.
        verticalArrangement = Arrangement.spacedBy(
            DueNorthLayout.StackGap,
            if (DueNorthTheme.hand.oneHanded) Alignment.Bottom else Alignment.Top,
        ),
    ) {
        val current = playing
        if (current == null) {
            Column(Modifier.entrance(entrance, 0)) {
                Text("nothing playing", style = DueNorthTheme.type.nowPlayingTitle, color = DueNorthTheme.colors.text)
                Text(
                    text = if (accessOn) "start something in your music app" else "turn on notification access in settings › privacy to see it here",
                    style = DueNorthTheme.type.status,
                    color = DueNorthTheme.colors.textSecondary,
                )
            }
            Box(Modifier.entrance(entrance, 1)) {
                ListRow(
                    name = "open music app",
                    compact = true,
                    onClick = {
                        val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
                    },
                )
            }
        } else {
            TrackInfo(current, Modifier.entrance(entrance, 0))
            Controls(
                isPlaying = current.isPlaying,
                onPrevious = repository::skipPrevious,
                onPlayPause = repository::togglePlayPause,
                onNext = repository::skipNext,
                modifier = Modifier.entrance(entrance, 1),
            )
        }
    }
}

@Composable
private fun TrackInfo(track: NowPlaying, modifier: Modifier) {
    Column(modifier) {
        val subtitle = listOfNotNull(track.artist, track.album).joinToString(" · ").lowercase()
        if (subtitle.isNotEmpty()) {
            Text(subtitle, style = DueNorthTheme.type.status, color = DueNorthTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AnimatedContent(
            targetState = track.title.lowercase(),
            transitionSpec = { fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS)) },
            label = "trackTitle",
        ) { title ->
            Text(title, style = DueNorthTheme.type.nowPlayingTitle, color = DueNorthTheme.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // The accent marks data: whether it's playing.
        Text(if (track.isPlaying) "playing" else "paused", style = DueNorthTheme.type.status, color = DueNorthTheme.colors.accentText)
    }
}

@Composable
private fun Controls(isPlaying: Boolean, onPrevious: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    // Previous · play · next always read left to right, even when the layout is mirrored.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.ControlGap), verticalAlignment = Alignment.CenterVertically) {
            ControlButton(DueNorthIcons.Previous, "previous", ringed = false, onClick = onPrevious)
            ControlButton(
                icon = if (isPlaying) DueNorthIcons.Pause else DueNorthIcons.Play,
                label = if (isPlaying) "pause" else "play",
                ringed = true,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onPlayPause()
                },
            )
            ControlButton(DueNorthIcons.Next, "next", ringed = false, onClick = onNext)
        }
    }
}

/** Flat 60dp button; the main one gets the same 2dp ring as the circled arrow. */
@Composable
private fun ControlButton(icon: ImageVector, label: String, ringed: Boolean, onClick: () -> Unit) {
    val colors = DueNorthTheme.colors
    Box(
        modifier = Modifier
            .size(DueNorthLayout.TapTarget)
            .clip(CircleShape)
            .then(if (ringed) Modifier.border(DueNorthLayout.ArrowStroke, colors.text, CircleShape) else Modifier)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, contentDescription = label, size = DueNorthLayout.ArrowGlyph)
    }
}
