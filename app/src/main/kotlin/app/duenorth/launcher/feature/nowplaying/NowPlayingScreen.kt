package app.duenorth.launcher.feature.nowplaying

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.DueNorthTheme

/**
 * Placeholder. Step 3 adds real now-playing info and controls via
 * MediaSession (the system's shared "what's playing" API), which works
 * with any music app and fully offline.
 */
@Composable
fun NowPlayingScreen(modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 22.dp, vertical = 16.dp)) {
        Text("nothing playing", style = DueNorthTheme.type.itemName, color = DueNorthTheme.colors.text)
        Text(
            "controls for your music app arrive in the next step",
            style = DueNorthTheme.type.status,
            color = DueNorthTheme.colors.textSecondary,
        )
    }
}
