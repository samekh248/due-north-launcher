package app.duenorth.launcher.data.music.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand

/**
 * The shuffle and repeat buttons on Android Auto's now playing screen (and
 * the phone's media notification).
 *
 * Auto draws now playing itself: play/pause, previous, next, a seek bar, the
 * cover and the queue all come from the session for free. Anything more is
 * a "media button preference": a button we describe (icon, label, the
 * command it sends), which Auto shows beside the transport controls.
 *
 *   ┌──────────────── now playing (drawn by Auto) ────────────────┐
 *   │  [cover]  song · artist                                     │
 *   │  ⏮   ⏯   ⏭        🔀 shuffle off    🔁 repeat all   ☰ queue │
 *   └────────────────────────────────────────────────────────────┘
 *                         └── these two come from here ──┘
 *
 * Each button shows the *current* mode (its icon changes), and tapping it
 * sends a custom command that LibraryCallback.onCustomCommand handles.
 * PlaybackService refreshes the buttons whenever the mode changes, from the
 * car, the phone or anywhere else, so they never show a stale state.
 */
@OptIn(UnstableApi::class) // CommandButton icons and media button preferences are marked "unstable"
internal object CarButtons {
    val SHUFFLE = SessionCommand("app.duenorth.launcher.SHUFFLE", Bundle.EMPTY)
    val REPEAT = SessionCommand("app.duenorth.launcher.REPEAT", Bundle.EMPTY)

    /** The buttons for how [player] is set right now. */
    fun forPlayer(player: Player): List<CommandButton> = listOf(
        CommandButton.Builder(if (player.shuffleModeEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF)
            .setDisplayName(if (player.shuffleModeEnabled) "shuffle on" else "shuffle off")
            .setSessionCommand(SHUFFLE)
            .build(),
        CommandButton.Builder(
            when (player.repeatMode) {
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                else -> CommandButton.ICON_REPEAT_OFF
            },
        )
            .setDisplayName(
                when (player.repeatMode) {
                    Player.REPEAT_MODE_ONE -> "repeat one"
                    Player.REPEAT_MODE_ALL -> "repeat all"
                    else -> "repeat off"
                },
            )
            .setSessionCommand(REPEAT)
            .build(),
    )

    /** What a tap does: flips shuffle, or steps repeat off → all → one → off (the phone's order). */
    fun handle(command: SessionCommand, player: Player): Boolean {
        when (command.customAction) {
            SHUFFLE.customAction -> player.shuffleModeEnabled = !player.shuffleModeEnabled
            REPEAT.customAction -> player.repeatMode = nextRepeat(player.repeatMode)
            else -> return false
        }
        return true
    }
}

/**
 * off → all → one → off, the same order as the phone's repeat button.
 * (Outside CarButtons so unit tests can call it without building its
 * SessionCommands, which need a real Android Bundle.)
 */
internal fun nextRepeat(mode: Int): Int = when (mode) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}
