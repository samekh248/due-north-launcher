package app.duenorth.launcher

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.duenorth.launcher.core.designsystem.DueNorthMotion
import app.duenorth.launcher.core.designsystem.LocalNavDirection
import app.duenorth.launcher.core.designsystem.NavDirection
import app.duenorth.launcher.core.designsystem.components.BottomBar
import app.duenorth.launcher.core.designsystem.components.DueNorthShell
import app.duenorth.launcher.core.util.rememberDayWord
import app.duenorth.launcher.data.background.rememberBackgroundImage
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.feature.allapps.AllAppsScreen
import app.duenorth.launcher.feature.home.HomeScreen
import app.duenorth.launcher.feature.nowplaying.NowPlayingScreen
import app.duenorth.launcher.feature.settings.SettingsCategoryScreen
import app.duenorth.launcher.feature.settings.SettingsScreen
import app.duenorth.launcher.feature.settings.SettingsSearchScreen
import app.duenorth.launcher.navigation.AllAppsRoute
import app.duenorth.launcher.navigation.HomeRoute
import app.duenorth.launcher.navigation.Navigator
import app.duenorth.launcher.navigation.NowPlayingRoute
import app.duenorth.launcher.navigation.SettingsCategoryRoute
import app.duenorth.launcher.navigation.SettingsRoute
import app.duenorth.launcher.navigation.SettingsSearchRoute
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

    // Your own photo behind the glass, if you picked one (settings › look).
    val backgroundImage = rememberBackgroundImage(appContainer().backgroundImage, settings.backgroundImage)

    DueNorthShell(
        chrome = chrome,
        backgroundImage = backgroundImage,
        onArrowClick = navigator::onArrow,
        // The search button means "search apps" on home and "search settings" in settings.
        onSearchClick = {
            if (chrome.bottomBar == BottomBar.Settings) navigator.openSettingsSearch() else navigator.openAllApps(focusSearch = true)
        },
        onSettingsClick = navigator::openSettings,
    ) {
        // Read on every recomposition (which every back stack change causes),
        // so each new screen's rows know which side to rise in from.
        // (Reading backStack.size subscribes this scope to back stack changes.)
        val direction = if (backStack.size >= 0 && navigator.lastMoveWasBack) NavDirection.Back else NavDirection.Forward
        CompositionLocalProvider(LocalNavDirection provides direction) {
            NavDisplay(
                backStack = backStack,
                onBack = { navigator.back() },
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(), // keeps scroll position etc. per screen
                    rememberViewModelStoreNavEntryDecorator(),      // gives each screen its own ViewModels
                ),
                // Screens cross-fade; the motion comes from their rows rising in (see Entrance.kt).
                transitionSpec = { screenTransition() },
                popTransitionSpec = { screenTransition() },
                predictivePopTransitionSpec = { _ -> screenTransition() },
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
                    entry<SettingsSearchRoute> {
                        SettingsSearchScreen()
                    }
                },
            )
        }
    }
}

/**
 * The old screen fades out quickly while the new one fades in; the new
 * screen's rows then rise in from the side (or just fade, with reduce motion).
 * Keeping the container transition a pure fade avoids "double motion".
 */
private fun screenTransition(): ContentTransform =
    fadeIn(tween(DueNorthMotion.CROSSFADE_MS)) togetherWith fadeOut(tween(DueNorthMotion.FADE_OUT_MS))
