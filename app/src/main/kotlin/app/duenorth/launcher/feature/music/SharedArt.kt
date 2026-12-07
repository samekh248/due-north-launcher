package app.duenorth.launcher.feature.music

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/*
 * The album art "grows" from the mini player into now playing (and shrinks
 * back on the way out). Compose calls this a shared element transition:
 *
 *   music hub                         now playing
 *   ┌───────────────────┐             ┌───────────────────┐
 *   │                   │             │  ┌─────────────┐  │
 *   │ [▪] song   ▶      │  ───────▶   │  │     art     │  │
 *   └───────────────────┘             │  └─────────────┘  │
 *        mini player art   same key   └───────────────────┘
 *
 * Two composables tagged with the same key, on two screens, while the
 * navigation animation runs: Compose draws one picture flying between their
 * positions and sizes instead of two separate fades.
 *
 * DueNorthApp wraps NavDisplay in a SharedTransitionLayout and hands its
 * scope down through [LocalSharedTransitionScope]. Each screen's own
 * animation comes from Navigation 3's LocalNavAnimatedContentScope.
 */

/** Null outside DueNorthApp (previews, tests): [sharedArt] then does nothing. */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The key both ends use for the now playing cover. */
const val NOW_PLAYING_ART_KEY = "now-playing-art"

/**
 * Tags this element as one end of the art's flight. With reduce motion the
 * screens just cross-fade, so this steps aside.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedArt(key: String = NOW_PLAYING_ART_KEY): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    if (!DueNorthTheme.motion.fullMotion) return this
    val screen = LocalNavAnimatedContentScope.current
    return with(shared) {
        this@sharedArt.sharedElement(rememberSharedContentState(key), animatedVisibilityScope = screen)
    }
}
