package app.duenorth.launcher

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.DueNorthShell
import app.duenorth.launcher.core.util.rememberDayWord
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.allapps.AllAppsScreen
import app.duenorth.launcher.feature.home.HomeScreen
import app.duenorth.launcher.feature.nowplaying.NowPlayingScreen
import app.duenorth.launcher.feature.settings.SettingsCategoryScreen
import app.duenorth.launcher.feature.settings.SettingsScreen
import app.duenorth.launcher.navigation.AllAppsRoute
import app.duenorth.launcher.navigation.HomeRoute
import app.duenorth.launcher.navigation.Navigator
import app.duenorth.launcher.navigation.NowPlayingRoute
import app.duenorth.launcher.navigation.SettingsCategoryRoute
import app.duenorth.launcher.navigation.SettingsRoute
import app.duenorth.launcher.navigation.shellChromeFor

/**
 * The root composable: one persistent shell, with the current destination
 * rendered inside it.
 *
 *   DueNorthApp
 *   └─ DueNorthShell (title · ghost word · arrow · bottom bar; never rebuilt)
 *      └─ NavDisplay (swaps the content: home / all apps / settings …)
 */
@Composable
fun DueNorthApp(settings: LauncherSettings, homePresses: Int) {
    // The back stack is a list we own. It survives rotation and process death.
    val backStack = rememberNavBackStack(HomeRoute)
    val navigator = remember(backStack) { Navigator(backStack) }

    // Home button pressed while we're already in front → back to home.
    LaunchedEffect(homePresses) { if (homePresses > 0) navigator.goHome() }

    val chrome = shellChromeFor(
        route = backStack.last(),
        dayWord = rememberDayWord(),
        showGhostWord = settings.showGhostWord,
    )

    DueNorthShell(
        chrome = chrome,
        onArrowClick = navigator::onArrow,
        onSearchClick = { navigator.openAllApps(focusSearch = true) },
        onSettingsClick = navigator::openSettings,
    ) {
        val fullMotion = DueNorthTheme.motion.fullMotion
        NavDisplay(
            backStack = backStack,
            onBack = { navigator.back() },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(), // keeps scroll position etc. per screen
                rememberViewModelStoreNavEntryDecorator(),      // gives each screen its own ViewModels
            ),
            transitionSpec = { screenTransition(forward = true, fullMotion) },
            popTransitionSpec = { screenTransition(forward = false, fullMotion) },
            predictivePopTransitionSpec = { _ -> screenTransition(forward = false, fullMotion) },
            entryProvider = entryProvider {
                entry<HomeRoute> {
                    HomeScreen(settings = settings, onOpenNowPlaying = { navigator.open(NowPlayingRoute) })
                }
                entry<AllAppsRoute> { route ->
                    AllAppsScreen(focusSearch = route.focusSearch)
                }
                entry<NowPlayingRoute> {
                    NowPlayingScreen()
                }
                entry<SettingsRoute> {
                    SettingsScreen(onOpenCategory = { navigator.open(SettingsCategoryRoute(it)) })
                }
                entry<SettingsCategoryRoute> { route ->
                    SettingsCategoryScreen(category = route.category)
                }
            },
        )
    }
}

/**
 * Content slides a little and fades (forward → from the right, back → from
 * the left). With reduce motion: a plain cross-fade.
 */
private fun screenTransition(forward: Boolean, fullMotion: Boolean): ContentTransform {
    if (!fullMotion) {
        return fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.CROSSFADE_MS))
    }
    val slide = tween<androidx.compose.ui.unit.IntOffset>(DueNorthMotion.SCREEN_CHANGE_MS, easing = DueNorthMotion.EaseOutExpo)
    val direction = if (forward) 1 else -1
    return (slideInHorizontally(slide) { width -> direction * width / 5 } + fadeIn(tween(300))) togetherWith
        (slideOutHorizontally(slide) { width -> -direction * width / 5 } + fadeOut(tween(150)))
}
