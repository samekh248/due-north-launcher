package app.duenorth.launcher

import app.duenorth.launcher.feature.music.rememberNowPlayingArt
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import app.duenorth.launcher.feature.music.LocalSharedTransitionScope
import app.duenorth.launcher.feature.music.PlaylistScreen
import app.duenorth.launcher.navigation.PlaylistRoute
import app.duenorth.launcher.navigation.DownloadsRoute
import app.duenorth.launcher.feature.music.DownloadsScreen
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.duenorth.launcher.core.designsystem.SwipeDirection
import app.duenorth.launcher.core.designsystem.swipeToNavigate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.DueNorthShell
import app.duenorth.launcher.core.util.rememberDayWord
import app.duenorth.launcher.data.background.rememberBackgroundImage
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.allapps.AllAppsScreen
import app.duenorth.launcher.feature.home.HomeScreen
import app.duenorth.launcher.feature.home.rememberArrowShortcuts
import app.duenorth.launcher.feature.music.AlbumScreen
import app.duenorth.launcher.feature.music.ArtistScreen
import app.duenorth.launcher.feature.music.MusicHubScreen
import app.duenorth.launcher.feature.music.QueueScreen
import app.duenorth.launcher.feature.nowplaying.NowPlayingScreen
import app.duenorth.launcher.feature.settings.SettingsCategoryScreen
import app.duenorth.launcher.feature.settings.SettingsScreen
import app.duenorth.launcher.navigation.AlbumRoute
import app.duenorth.launcher.navigation.AllAppsRoute
import app.duenorth.launcher.navigation.ArtistRoute
import app.duenorth.launcher.navigation.MusicChrome
import app.duenorth.launcher.navigation.MusicRoute
import app.duenorth.launcher.navigation.HomeRoute
import app.duenorth.launcher.navigation.Navigator
import app.duenorth.launcher.navigation.NowPlayingRoute
import app.duenorth.launcher.navigation.QueueRoute
import app.duenorth.launcher.navigation.SettingsCategoryRoute
import app.duenorth.launcher.navigation.SettingsRoute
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
    // The back stack is a list we own. It survives rotation and process death.
    val backStack = rememberNavBackStack(HomeRoute)
    val navigator = remember(backStack) { Navigator(backStack) }

    // Home button pressed while we're already in front → back to home.
    LaunchedEffect(homePresses) { if (homePresses > 0) navigator.goHome() }

    // The media notification was tapped → now playing.
    LaunchedEffect(nowPlayingRequests) { if (nowPlayingRequests > 0) navigator.showNowPlayingFromOutside() }

    // "DN Launcher Settings" tapped in an apps list → settings.
    LaunchedEffect(settingsRequests) { if (settingsRequests > 0) navigator.openSettings() }

    // Which music hub pivot is showing. Lives here (not in the hub) because
    // the shell's ghost word and title parallax follow it too.
    var musicPivot by rememberSaveable { mutableIntStateOf(0) }
    val player by appContainer().musicPlayer.state.collectAsStateWithLifecycle()

    val chrome = shellChromeFor(
        route = backStack.last(),
        dayWord = rememberDayWord(),
        showGhostWord = settings.showGhostWord,
        marqueeText = settings.marqueeText,
        music = MusicChrome(pivot = musicPivot, artist = player.current?.artist),
    )

    // Your own photo behind the glass, if you picked one (settings › look).
    val photo = rememberBackgroundImage(appContainer().backgroundImage, settings.backgroundImage)

    // settings › look › album art behind the glass: while music plays, its cover
    // takes the photo's place (it's blurred by the glass, so a modest size is plenty).
    val playing by appContainer().nowPlaying.nowPlaying.collectAsStateWithLifecycle()
    val albumArt = rememberNowPlayingArt(
        playing.takeIf { settings.albumArtBackground && it?.isPlaying == true },
        ALBUM_ART_BACKGROUND_PX,
    )
    val backgroundImage = albumArt ?: photo

    val settingsRepository = appContainer().settingsRepository

    // Swipes pan the panorama (SwipeToNavigate.kt): swipe left on home for all
    // apps, swipe right on all apps or settings for home. When a swipe moves
    // you, the screens pan sideways instead of the usual rise from below, so
    // the motion carries on the way your finger was going. Set by the swipe,
    // and cleared once home has arrived (after its transition was picked),
    // so all apps opened by a swipe also pans when you go back with the arrow.
    var panSideways by remember { mutableStateOf(false) }
    val current = backStack.last()
    LaunchedEffect(current) { if (current is HomeRoute) panSideways = false }
    val swipeHome = {
        panSideways = true
        navigator.goHome()
    }

    // Press and hold the arrow on home: your shortcuts bloom out around it.
    val arrowMenu = rememberArrowShortcuts(settings, enabled = current == HomeRoute, onOpenSettings = navigator::openSettings)

    DueNorthShell(
        chrome = chrome,
        arrowMenu = arrowMenu,
        backgroundImage = backgroundImage,
        onArrowClick = navigator::onArrow,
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
                    // Screens rise in from the bottom and sink away (see screenTransition below).
                    // (Unless all apps was opened by a swipe: then it pans sideways, see panTransition.)
                    // (Unless a swipe did it: then it pans sideways, see panTransition.)
                    transitionSpec = { if (panSideways) panTransition(fullMotion, forward = true) else screenTransition(fullMotion) },
                    popTransitionSpec = { if (panSideways) panTransition(fullMotion, forward = false) else screenTransition(fullMotion) },
                    predictivePopTransitionSpec = { _ ->
                        if (panSideways) panTransition(fullMotion, forward = false) else screenTransition(fullMotion)
                    },
                    entryProvider = entryProvider {
                        entry<HomeRoute> {
                            HomeScreen(
                                settings = settings,
                                onOpenMusic = navigator::openMusic,
                                onOpenNowPlaying = navigator::openNowPlaying,
                                onOpenSettings = navigator::openSettings,
                                onSwipeToAllApps = {
                                    panSideways = true
                                    navigator.openAllApps()
                                },
                            )
                        }
                        entry<AllAppsRoute> { route ->
                            SwipeHome(swipeHome) { AllAppsScreen(focusSearch = route.focusSearch) }
                        }
                        entry<MusicRoute> {
                            MusicHubScreen(
                                pivot = musicPivot,
                                onPivotChange = { musicPivot = it },
                                onOpenAlbum = { navigator.open(AlbumRoute(it.id, it.title, it.artist)) },
                                onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                onOpenPlaylist = { id, name -> navigator.open(PlaylistRoute(id, name)) },
                                onOpenDownloads = { navigator.open(DownloadsRoute) },
                                onOpenNowPlaying = navigator::openNowPlaying,
                            )
                        }
                        entry<DownloadsRoute> {
                            DownloadsScreen(
                                onOpenAlbum = { id, title, artist -> navigator.open(AlbumRoute(id, title, artist)) },
                                onOpenNowPlaying = navigator::openNowPlaying,
                            )
                        }
                        entry<PlaylistRoute> { route ->
                            PlaylistScreen(
                                playlistId = route.id,
                                onOpenAlbum = { navigator.open(AlbumRoute(it.id, it.title, it.artist)) },
                                onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                onDeleted = navigator::back,
                                onOpenNowPlaying = navigator::openNowPlaying,
                            )
                        }
                        entry<AlbumRoute> { route ->
                            AlbumScreen(
                                albumId = route.albumId,
                                onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                onOpenNowPlaying = navigator::openNowPlaying,
                            )
                        }
                        entry<ArtistRoute> { route ->
                            ArtistScreen(
                                name = route.name,
                                onOpenAlbum = { navigator.open(AlbumRoute(it.id, it.title, it.artist)) },
                                onOpenNowPlaying = navigator::openNowPlaying,
                            )
                        }
                        entry<NowPlayingRoute> {
                            NowPlayingScreen(
                                onOpenQueue = { navigator.open(QueueRoute) },
                                onOpenAlbum = { id, title, artist -> navigator.open(AlbumRoute(id, title, artist)) },
                                onOpenArtist = { navigator.open(ArtistRoute(it)) },
                                onOpenLibrary = navigator::openMusic,
                            )
                        }
                        entry<QueueRoute> {
                            QueueScreen(onOpenNowPlaying = navigator::back)
                        }
                        entry<SettingsRoute> {
                            SwipeHome(swipeHome) { SettingsScreen(onOpenCategory = { navigator.open(SettingsCategoryRoute(it)) }, onOpenDownloads = { navigator.open(DownloadsRoute) }) }
                        }
                        entry<SettingsCategoryRoute> { route ->
                            SwipeHome(swipeHome) { SettingsCategoryScreen(category = route.category, onOpenDownloads = { navigator.open(DownloadsRoute) }) }
                        }
                    },
                )
            }
        }
    }
}

/**
 * Every built-in screen comes up from the bottom and goes away downward,
 * so it appears and disappears where your thumb comes from:
 *
 *   opening  ▲  new screen slides up 1/14 of the height and fades in
 *   closing  ▼  old screen sinks down and fades out, quicker
 *
 * Its rows then finish rising in one by one (see Entrance.kt).
 * The same spec runs for back and for the predictive back gesture, where
 * your finger drives it. With reduce motion it is a plain cross-fade.
 */
private fun screenTransition(fullMotion: Boolean): ContentTransform {
    if (!fullMotion) {
        return fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS))
    }
    val enter = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) +
        slideInVertically(tween(DueNorthMotion.SCREEN_ENTER_MS, easing = DueNorthMotion.EaseOutExpo)) { height ->
            (height * DueNorthMotion.SCREEN_SLIDE_FRACTION).toInt() // starts below (positive y is down)
        }
    val exit = fadeOut(tween(DueNorthMotion.SCREEN_EXIT_MS)) +
        slideOutVertically(tween(DueNorthMotion.SCREEN_EXIT_MS)) { height ->
            (height * DueNorthMotion.SCREEN_SLIDE_FRACTION).toInt() // sinks down
        }
    return enter togetherWith exit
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
 * When a swipe moves you, the screens pan sideways, like one long panorama
 * with all apps and settings off to the right of home (where the arrow points).
 *
 *   forward  ◀  home carries on out to the left (from wherever your finger
 *               left it), all apps glides in from the right
 *   back     ▶  the same in reverse: home glides in from the left
 *
 * With reduce motion it is a plain cross-fade.
 */
private fun panTransition(fullMotion: Boolean, forward: Boolean): ContentTransform {
    if (!fullMotion) {
        return fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS))
    }
    // +1: the new screen comes from the right. Slide offsets are screen
    // pixels, so this holds in the mirrored right-hand layout too.
    val from = if (forward) 1 else -1
    val enter = fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) +
        slideInHorizontally(tween(DueNorthMotion.SCREEN_ENTER_MS, easing = DueNorthMotion.EaseOutExpo)) { width ->
            (width * DueNorthMotion.PAN_SLIDE_FRACTION).toInt() * from
        }
    val exit = fadeOut(tween(DueNorthMotion.SCREEN_EXIT_MS)) +
        slideOutHorizontally(tween(DueNorthMotion.SCREEN_EXIT_MS)) { width ->
            -(width * DueNorthMotion.PAN_SLIDE_FRACTION).toInt() * from
        }
    return enter togetherWith exit
}

/** Album covers behind the glass are decoded at this size: sharp enough under a 26dp blur. */
private const val ALBUM_ART_BACKGROUND_PX = 720
