package app.duenorth.launcher.core.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/*
 * In one-handed mode the bottom strip of the screen belongs to the arrow:
 *
 *   │ row                        │
 *   │ row                        │  ← every menu's last row ends on this line
 *   │ search…               (→)  │  ← the strip: a screen may put a field here
 *   └────────────────────────────┘
 *
 * A screen fills the strip by calling `BottomStrip { … }` from anywhere in its
 * content. The shell draws it beside the arrow. (Like a React portal: declared
 * in the screen, rendered by the shell.) Leaving the screen clears it.
 */

/** What the strip currently shows. The shell owns one and provides it. */
@Stable
class BottomStripState {
    var content: (@Composable () -> Unit)? by mutableStateOf(null)
        internal set
    internal var owner: Any? = null
}

val LocalBottomStrip = staticCompositionLocalOf { BottomStripState() }

/** Shows [content] in the shell's bottom strip while this composable is on screen. */
@Composable
fun BottomStrip(content: @Composable () -> Unit) {
    val strip = LocalBottomStrip.current
    val owner = remember { Any() }
    // Always call the newest lambda, without re-registering on every recomposition.
    val latest by rememberUpdatedState(content)
    DisposableEffect(strip) {
        strip.owner = owner
        strip.content = { latest() }
        onDispose {
            // During a screen change the next screen may already own the strip: leave it be.
            if (strip.owner === owner) {
                strip.owner = null
                strip.content = null
            }
        }
    }
}
