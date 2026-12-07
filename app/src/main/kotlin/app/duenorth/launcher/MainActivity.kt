package app.duenorth.launcher

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.playback.PlaybackService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The single Activity. On Android an Activity is roughly "a window"; with
 * Compose we only need one, and every screen is a composable inside it.
 */
class MainActivity : ComponentActivity() {

    /**
     * Bumped every time the user presses the Home button while we're already
     * the foreground launcher. The UI watches it and jumps back to home.
     */
    private var homePresses by mutableIntStateOf(0)

    /** Bumped when the music notification is tapped: the UI opens now playing. */
    private var nowPlayingRequests by mutableIntStateOf(0)

    /** Bumped when "DN Launcher Settings" is opened from an apps list: the UI opens settings. */
    private var settingsRequests by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Draw behind the status and navigation bars; we pad content ourselves.
        enableEdgeToEdge()

        // A launcher must never "close" on Back. This callback is registered
        // first, so it has the lowest priority: Navigation's own back handling
        // (registered later, inside Compose) wins whenever there's somewhere to
        // go back to. Only at the root does Back land here, and we ignore it.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = Unit
            },
        )

        // singleTask launch mode means Home presses arrive here, not in onCreate.
        addOnNewIntentListener { intent ->
            if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
                homePresses++
            }
            if (intent.action == PlaybackService.ACTION_OPEN_NOW_PLAYING) nowPlayingRequests++
            if (SettingsShortcut.opened(intent)) settingsRequests++
            if (playFromSearch(intent)) nowPlayingRequests++
        }
        // Started cold (the app wasn't running) by a notification tap, or by "DN Launcher Settings".
        if (savedInstanceState == null) {
            if (intent?.action == PlaybackService.ACTION_OPEN_NOW_PLAYING) nowPlayingRequests++
            if (SettingsShortcut.opened(intent)) settingsRequests++
            if (playFromSearch(intent)) nowPlayingRequests++
        }

        val settingsFlow = (application as DueNorthApplication).container.settingsRepository.settings

        setContent {
            // null until DataStore has been read once (a few ms). Until then the
            // XML theme's window background shows, so there's no flash.
            val settings by settingsFlow.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent

            DueNorthTheme(settings = current) {
                DueNorthApp(
                    settings = current,
                    homePresses = homePresses,
                    nowPlayingRequests = nowPlayingRequests,
                    settingsRequests = settingsRequests,
                )
            }
        }
    }

    /**
     * The assistant's "play … on due north" (MEDIA_PLAY_FROM_SEARCH): plays
     * the songs that match, or shuffles everything for "play some music".
     * Returns true when it was such a request, so now playing opens.
     */
    private fun playFromSearch(intent: Intent?): Boolean {
        if (intent?.action != MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) return false
        val query = intent.getStringExtra(SearchManager.QUERY).orEmpty()
        val container = (application as DueNorthApplication).container
        lifecycleScope.launch {
            val state = withTimeoutOrNull(5_000) { container.musicLibrary.state.first { it !is LibraryState.Loading } }
            val library = (state as? LibraryState.Ready)?.library ?: return@launch
            val songs = if (query.isBlank()) library.songs else library.search(query)
            if (songs.isNotEmpty()) container.musicPlayer.play(songs, shuffle = query.isBlank())
        }
        return true
    }
}
