package app.duenorth.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.ModeMotion
import app.duenorth.launcher.core.designsystem.SportyType
import app.duenorth.launcher.core.designsystem.SwipeDirection
import app.duenorth.launcher.core.designsystem.TimerMotion
import app.duenorth.launcher.core.designsystem.components.DueNorthShell
import app.duenorth.launcher.core.designsystem.components.ModeSwitcher
import app.duenorth.launcher.core.designsystem.components.acrylicFrost
import app.duenorth.launcher.core.designsystem.components.belowHeader
import app.duenorth.launcher.core.designsystem.swipeToNavigate
import app.duenorth.launcher.core.util.rememberDayWord
import app.duenorth.launcher.data.background.rememberBackgroundImage
import app.duenorth.launcher.data.music.library.MusicShortcut
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.Modes
import app.duenorth.launcher.data.timer.TimerScreen
import app.duenorth.launcher.feature.allapps.AllAppsScreen
import app.duenorth.launcher.feature.home.HomeScreen
import app.duenorth.launcher.feature.home.rememberArrowShortcuts
import app.duenorth.launcher.feature.music.ActiveDownloadsScreen
import app.duenorth.launcher.feature.music.AlbumScreen
import app.duenorth.launcher.feature.music.ArtistScreen
import app.duenorth.launcher.feature.music.DownloadsScreen
import app.duenorth.launcher.feature.music.LocalSharedTransitionScope
import app.duenorth.launcher.feature.music.MusicHubScreen
import app.duenorth.launcher.feature.music.MusicPivot
import app.duenorth.launcher.feature.music.PlaylistScreen
import app.duenorth.launcher.feature.music.rememberNowPlayingArt
import app.duenorth.launcher.feature.nowplaying.NowPlayingScreen
import app.duenorth.launcher.feature.nowplaying.showsOwnPlayer
import app.duenorth.launcher.feature.settings.SettingsCategory
import app.duenorth.launcher.feature.settings.SettingsCategoryScreen
import app.duenorth.launcher.feature.settings.SettingsScreen
import app.duenorth.launcher.feature.settings.modeSummary
import app.duenorth.launcher.feature.timer.WorkoutTimerOverlay
import app.duenorth.launcher.navigation.AlbumRoute
import app.duenorth.launcher.navigation.AllAppsRoute
import app.duenorth.launcher.navigation.ArtistRoute
import app.duenorth.launcher.navigation.ActiveDownloadsRoute
import app.duenorth.launcher.navigation.DownloadsRoute
import app.duenorth.launcher.navigation.HomeRoute
import app.duenorth.launcher.navigation.MusicChrome
import app.duenorth.launcher.navigation.MusicRoute
import app.duenorth.launcher.navigation.Navigator
import app.duenorth.launcher.navigation.NowPlayingRoute
import app.duenorth.launcher.navigation.PlaylistRoute
import app.duenorth.launcher.navigation.SettingsCategoryRoute
import app.duenorth.launcher.navigation.SettingsRoute
import app.duenorth.launcher.navigation.panTransition
import app.duenorth.launcher.navigation.screenTransition
import app.duenorth.launcher.navigation.shellChromeFor

/**
 * The root composable: one persistent shell, with the current destination
 * rendered inside it.
 *
 *   DueNorthApp
 *   └─ DueNorthShell (title · ghost word · arrow; never rebuilt)
 *      └─ NavDisplay (swaps the content: home / all apps / settings …)
 */
@OptIn(ExperimentalSharedTransitionApi::class) // SharedTransitionLayout (album art flight, SharedArt.kt)
@Composable
fun DueNorthApp(settings: LauncherSettings, homePresses: Int, nowPlayingRequests: Int, settingsRequests: Int) {
    // A music mode (like the built-in "music"): the music hub takes home's place at
    // the bottom of the back stack, so the launcher opens straight to it and
    // home is never shown. Picked before the first frame, so there's no flash of home.
    val rootRoute = if (settings.musicOnly) MusicRoute else HomeRoute

    // The back stack is a list we own. It survives rotation and process death.
    val backStack = rememberNavBackStack(rootRoute)
    val navigator = remember(backStack) { Navigator(backStack) }

    // Switched to or from a music mode (or a restored back stack from the other
    // one): swap the root. Settings stays open on top; Back lands on the new root.
    LaunchedEffect(rootRoute) { navigator.setRoot(rootRoute) }

    // Leaving the launcher (you opened an app): let go of any text field.
    //
    // Why: Compose remembers which text field had focus. If the all-apps search
    // (or a settings field) was focused when you left, then on the way back the
    // window regains focus, Compose restarts typing in that field and asks for
    // the keyboard... and a moment later the Home press clears the screen and
    // the keyboard drops again. That was the "keyboard flashes for a second" bug.
    //
    //   open app ──► ON_STOP: clear focus + hide keyboard
    //   press home ─► window refocuses, nothing is focused, no keyboard
    //
    // ON_STOP (not ON_PAUSE) so a brief interruption, like a permission dialog,
    // doesn't steal your cursor while you're still on the screen.
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        keyboard?.hide()
        focusManager.clearFocus(force = true)
    }

    // The media notification was tapped → now playing.
    LaunchedEffect(nowPlayingRequests) { if (nowPlayingRequests > 0) navigator.showNowPlayingFromOutside() }

    // "DN Launcher Settings" tapped in an apps list → settings.
    LaunchedEffect(settingsRequests) { if (settingsRequests > 0) navigator.openSettings() }

    // Which music hub pivot is showing. Lives here (not in the hub) because
    // the shell's ghost word and title parallax follow it too.
    var musicPivot by rememberSaveable { mutableIntStateOf(0) }
    // Where the hub is mid-swipe (2.4 = 40% of the way from albums to songs).
    // The hub writes it every frame; the shell reads it only while drawing, so a
    // swipe redraws the title and ghost word without recomposing the app.
    val musicPanorama = remember { mutableFloatStateOf(0f) }

    val workoutTimer = appContainer().workoutTimer
    // Home button pressed while we're already in front → back to the root (home, or the
    // music hub in music only mode), and music lands on its own home section next time.
    LaunchedEffect(homePresses) {
        if (homePresses > 0) {
            // Home also puts the timer away (a running one keeps running).
            workoutTimer.close()
            navigator.goHome()
            musicPivot = MusicPivot.Home.ordinal
        }
    }
    val container = appContainer()
    // The root only needs the artist's name (for now playing's ghost word) and the
    // song's title (for the music screens' scrolling header).
    // derivedStateOf: we hold the player's State without reading it here, and
    // only those two are read from it. So play/pause, seeks and queue changes
    // don't recompose the whole app from the top; a new song does.
    val playerState = container.musicPlayer.state.collectAsStateWithLifecycle()
    val artist by remember { derivedStateOf { playerState.value.current?.artist } }
    val song by remember { derivedStateOf { playerState.value.current?.title } }
    val nowPlayingState = container.nowPlaying.nowPlaying.collectAsStateWithLifecycle()
    // Now playing shows our own player (its cover fills the top), not another app's or nothing.
    val coverShown by remember {
        derivedStateOf { showsOwnPlayer(playerState.value, nowPlayingState.value, container.nowPlaying::isOwn) }
    }

    val chrome = shellChromeFor(
        route = backStack.last(),
        dayWord = rememberDayWord(),
        showGhostWord = settings.showGhostWord,
        marqueeText = settings.activeMarqueeText,
        music = MusicChrome(pivot = musicPivot, artist = artist, song = song, panorama = musicPanorama, coverShown = coverShown),
        musicOnly = settings.musicOnly,
        quickAccessOn = settings.arrowShortcutsOn,
        sportyHome = Modes.usesSportyType(settings.activeModeId),
    )

    // Your own photo behind the glass, if you picked one (settings › look).
    val photo = rememberBackgroundImage(container.backgroundImage, settings.backgroundImage)

    // The playing song's cover takes the photo's place behind the glass (it's blurred,
    // so a modest size is plenty):
    //   on now playing  always, paused too, so the page takes its colours from the music
    //   elsewhere       while music plays, if settings › look › album art is on
    // The same trick: only "what's playing right now, if the setting is on".
    val onNowPlaying = backStack.last() == NowPlayingRoute
    val playingSong by remember(settings.albumArtBackground, onNowPlaying) {
        derivedStateOf { nowPlayingState.value?.takeIf { onNowPlaying || (settings.albumArtBackground && it.isPlaying) } }
    }
    val albumArt = rememberNowPlayingArt(playingSong, ALBUM_ART_BACKGROUND_PX)
    val backgroundImage = albumArt ?: photo

    val settingsRepository = container.settingsRepository

    // Swipes pan the panorama (SwipeToNavigate.kt): swipe left on home for all
    // apps, swipe right on all apps or settings for home. When a swipe moves
    // you, the screens pan sideways instead of the usual rise from below, so
    // the motion carries on the way your finger was going. Set by the swipe,
    // and cleared once home has arrived (after its transition was picked),
    // so all apps opened by a swipe also pans when you go back with the arrow.
    var panSideways by remember { mutableStateOf(false) }
    val current = backStack.last()
    // At the root: home, or the music hub in a music mode.
    val atRoot = backStack.size == 1
    LaunchedEffect(current) { if (atRoot) panSideways = false }
    val swipeHome = {
        panSideways = true
        navigator.goHome()
    }

    // Press and hold the arrow on home (or the music hub standing in for it): your shortcuts
    // bloom out around it. Apps on home; your music in a music mode (MusicShortcuts.kt).
    val arrowMenu = rememberArrowShortcuts(
        settings,
        enabled = atRoot,
        onOpenSettings = navigator::openSettings,
        onAddApp = navigator::pickQuickAccessApp,
        onOpenMusic = { shortcut ->
            when (shortcut) {
                is MusicShortcut.AlbumItem -> shortcut.album.let { navigator.open(AlbumRoute(it.id, it.title, it.artist)) }
                is MusicShortcut.ArtistItem -> navigator.open(ArtistRoute(shortcut.artist.name))
                is MusicShortcut.PlaylistItem -> navigator.open(PlaylistRoute(shortcut.id, shortcut.name))
                is MusicShortcut.SongItem -> Unit // songs play right away (MusicShortcuts.kt)
            }
        },
    )

    // The dots at the top of home and the picker they unfold into (ModeSwitcher.kt).
    // Picking a mode only changes a setting: everything on screen follows from it.
    val modeSwitcher = remember(settings.modes, settings.activeModeId, settings.defaultModeId, settings.accent) {
        ModeSwitcher(
            names = settings.modes.map { Modes.cleanName(it.name, "unnamed") },
            summaries = settings.modes.map { modeSummary(settings, it) },
            active = settings.modes.indexOfFirst { it.id == settings.activeModeId }.coerceAtLeast(0),
            onPick = { index ->
                settingsRepository.update { s -> s.modes.getOrNull(index)?.let { s.copy(activeModeId = it.id) } ?: s }
            },
            onEdit = {
                navigator.openSettings()
                navigator.open(SettingsCategoryRoute(SettingsCategory.Modes))
            },
        )
    }

    // The workout timer's screens draw over everything, the shell included (feature/timer).
    // While one is open, the whole launcher behind it turns to acrylic, like quick access.
    // The animated value is only read inside the blur's draw step, so the root doesn't recompose per frame.
    val timerScreen by workoutTimer.screen.collectAsStateWithLifecycle()
    val timerFrost by animateFloatAsState(
        targetValue = if (timerScreen != TimerScreen.Closed) 1f else 0f,
        animationSpec = tween(if (timerScreen != TimerScreen.Closed) TimerMotion.OPEN_MS else TimerMotion.CLOSE_MS),
        label = "timerFrost",
    )
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().acrylicFrost { timerFrost }) {
            DueNorthShell(
                chrome = chrome,
                modes = modeSwitcher,
                arrowMenu = arrowMenu,
                backgroundImage = backgroundImage,
                onArrowClick = navigator::onArrow,
                onOpenSettings = navigator::openSettings,
                // Home only: double-tap beside the one-handed arrow → the other thumb.
                // Saved like any setting: it changes now and is written to disk in the background.
                onSwitchHand = if (current == HomeRoute) {
                    { settingsRepository.update { it.copy(hand = it.hand.otherHand) } }
                } else {
                    null
                },
            ) {
                // Reduce motion: screens only cross-fade.
                val fullMotion = DueNorthTheme.motion.fullMotion
                // How far home's rows slide when you switch modes, in pixels.
                val density = LocalDensity.current
                val modeShiftIn = with(density) { ModeMotion.RowsInShift.roundToPx() }
                val modeShiftOut = with(density) { ModeMotion.RowsOutShift.roundToPx() }
                // Lets the album art fly from the mini player into now playing (SharedArt.kt).
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        NavDisplay(
                            backStack = backStack,
                            onBack = { navigator.back() },
                            entryDecorators = listOf(
                                rememberSaveableStateHolderNavEntryDecorator(), // keeps scroll position etc. per screen
                                rememberViewModelStoreNavEntryDecorator(),      // gives each screen its own ViewModels
                            ),
                            // Screens rise in from the bottom and sink away, unless a swipe moved
                            // you: then they pan sideways (navigation/ScreenTransitions.kt).
                            transitionSpec = { if (panSideways) panTransition(fullMotion, forward = true) else screenTransition(fullMotion) },
                            popTransitionSpec = { if (panSideways) panTransition(fullMotion, forward = false) else screenTransition(fullMotion) },
                            predictivePopTransitionSpec = { _ ->
                                if (panSideways) panTransition(fullMotion, forward = false) else screenTransition(fullMotion)
                            },
                            entryProvider = entryProvider {
                                screen<HomeRoute> {
                                    // Switching modes swaps home's rows (ModeMotion): the old ones slip
                                    // left and fade, then the new mode's glide in and rise into place.
                                    // Each side draws its own mode, so the leaving rows stay as they were.
                                    AnimatedContent(
                                        targetState = settings.activeModeId,
                                        transitionSpec = { modeSwitchTransition(fullMotion, modeShiftIn, modeShiftOut) },
                                        label = "modeSwitch",
                                    ) { modeId ->
                                        // Workout's home is drawn in the sporty face; other modes keep the usual fonts.
                                        SportyType(enabled = Modes.usesSportyType(modeId)) {
                                            HomeScreen(
                                                settings = settings.copy(activeModeId = modeId),
                                                // Opening music from home starts on music home.
                                                onOpenMusic = {
                                                    musicPivot = MusicPivot.Home.ordinal
                                                    navigator.openMusic()
                                                },
                                                // The hub waits underneath now playing, so it starts there too.
                                                onOpenNowPlaying = {
                                                    musicPivot = MusicPivot.Home.ordinal
                                                    navigator.openNowPlaying()
                                                },
                                                onOpenSettings = navigator::openSettings,
                                                onSwipeToAllApps = {
                                                    panSideways = true
                                                    navigator.openAllApps()
                                                },
                                            )
                                        }
                                    }
                                }
                                screen<AllAppsRoute> { route ->
                                    SwipeHome(swipeHome) {
                                        AllAppsScreen(
                                            focusSearch = route.focusSearch,
                                            pickForQuickAccess = route.pickForQuickAccess,
                                            // Picked: straight back home, where the new bubble is waiting.
                                            onPicked = navigator::goHome,
                                        )
                                    }
                                }
                                screen<MusicRoute> {
                                    MusicHubScreen(
                                        pivot = musicPivot,
                                        onPivotChange = { musicPivot = it },
                                        panorama = musicPanorama,
                                        onOpenAlbum = { navigator.open(AlbumRoute(it.id, it.title, it.artist)) },
                                        onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                        onOpenPlaylist = { id, name -> navigator.open(PlaylistRoute(id, name)) },
                                        onOpenDownloads = { navigator.open(DownloadsRoute) },
                                        onOpenNowPlaying = navigator::openNowPlaying,
                                    )
                                }
                                screen<DownloadsRoute> {
                                    DownloadsScreen(
                                        onOpenAlbum = { id, title, artist -> navigator.open(AlbumRoute(id, title, artist)) },
                                        onOpenNowPlaying = navigator::openNowPlaying,
                                        onOpenActive = { navigator.open(ActiveDownloadsRoute) },
                                    )
                                }
                                screen<ActiveDownloadsRoute> {
                                    ActiveDownloadsScreen(onOpenNowPlaying = navigator::openNowPlaying)
                                }
                                screen<PlaylistRoute> { route ->
                                    PlaylistScreen(
                                        playlistId = route.id,
                                        onOpenAlbum = { navigator.open(AlbumRoute(it.id, it.title, it.artist)) },
                                        onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                        onDeleted = navigator::back,
                                        onOpenNowPlaying = navigator::openNowPlaying,
                                        onOpenActiveDownloads = { navigator.open(ActiveDownloadsRoute) },
                                    )
                                }
                                screen<AlbumRoute> { route ->
                                    AlbumScreen(
                                        albumId = route.albumId,
                                        onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                        onOpenNowPlaying = navigator::openNowPlaying,
                                        onOpenActiveDownloads = { navigator.open(ActiveDownloadsRoute) },
                                    )
                                }
                                screen<ArtistRoute> { route ->
                                    ArtistScreen(
                                        name = route.name,
                                        onOpenAlbum = { navigator.open(AlbumRoute(it.id, it.title, it.artist)) },
                                        onOpenNowPlaying = navigator::openNowPlaying,
                                    )
                                }
                                // entry, not screen: its cover starts at the very top of the screen.
                                entry<NowPlayingRoute> {
                                    NowPlayingScreen(
                                        onOpenAlbum = { id, title, artist -> navigator.open(AlbumRoute(id, title, artist)) },
                                        onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                        onOpenLibrary = navigator::openMusic,
                                    )
                                }
                                screen<SettingsRoute> {
                                    SwipeHome(swipeHome) { SettingsScreen(
                                        onOpenCategory = { navigator.open(SettingsCategoryRoute(it)) },
                                        onOpenDownloads = { navigator.open(DownloadsRoute) },
                                        onOpenActiveDownloads = { navigator.open(ActiveDownloadsRoute) },
                                    ) }
                                }
                                screen<SettingsCategoryRoute> { route ->
                                    SwipeHome(swipeHome) { SettingsCategoryScreen(
                                        category = route.category,
                                        onOpenDownloads = { navigator.open(DownloadsRoute) },
                                        onOpenActiveDownloads = { navigator.open(ActiveDownloadsRoute) },
                                    ) }
                                }
                            },
                        )
                    }
                }
            }
        }
        WorkoutTimerOverlay(frost = { timerFrost })
    }
}

/** A destination whose content starts below the title and the arrow: every screen but now playing. */
private inline fun <reified K : NavKey> EntryProviderScope<NavKey>.screen(noinline content: @Composable (K) -> Unit) {
    entry<K> { route -> Box(Modifier.belowHeader()) { content(route) } }
}

/**
 * Wraps a screen so swiping right on it (finger moving left to right) takes
 * you home, with the screen following your finger. A Box that fills the
 * space, so the screen inside lays out exactly as it did without it.
 */
@Composable
private fun SwipeHome(onSwipeHome: () -> Unit, screen: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().swipeToNavigate(SwipeDirection.Right, onSwipeHome)) { screen() }
}

/**
 * Home's rows when you switch modes (canvas board "the switch, frame by frame"):
 *
 *   0 ms     old rows slip 24dp left and fade        (ROWS_OUT_MS)
 *   110 ms   new rows glide in from 28dp right       (ROWS_IN_MS, ease-out-expo)
 *            while each rises into place, top first  (HomeScreen's own entrance)
 *
 * Reduce motion: one cross-fade.
 */
private fun AnimatedContentTransitionScope<String>.modeSwitchTransition(fullMotion: Boolean, inPx: Int, outPx: Int): ContentTransform {
    if (!fullMotion) {
        return fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
    }
    val enter = slideInHorizontally(tween(ModeMotion.ROWS_IN_MS, delayMillis = ModeMotion.ROWS_OUT_MS, easing = DueNorthMotion.EaseOutExpo)) { inPx } +
        fadeIn(tween(ModeMotion.ROWS_IN_MS, delayMillis = ModeMotion.ROWS_OUT_MS))
    val exit = slideOutHorizontally(tween(ModeMotion.ROWS_OUT_MS)) { -outPx } +
        fadeOut(tween(ModeMotion.ROWS_OUT_MS))
    // clip = false: rows mid-slide may spill a few dp past the edge instead of being cut.
    return (enter togetherWith exit) using SizeTransform(clip = false)
}

/** Album covers behind the glass are decoded at this size: sharp enough under a 26dp blur. */
private const val ALBUM_ART_BACKGROUND_PX = 720
