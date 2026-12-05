package app.duenorth.launcher.feature.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.data.settings.LauncherSettings

/**
 * The pinned rows on home. Each opens the user's *default* app for that job
 * (whatever dialer, camera, browser… they've chosen), so Due North never
 * needs to know package names.
 *
 * Status lines are placeholders in the skeleton; step 3 wires real data
 * (missed calls, unread count, now playing).
 */
enum class PinnedItem(val label: String, val icon: ImageVector) {
    Music("music", DueNorthIcons.Music),
    Phone("phone", DueNorthIcons.Phone),
    Messages("messages", DueNorthIcons.Messages),
    Camera("camera", DueNorthIcons.Camera),
    Photos("photos", DueNorthIcons.Photos),
    Browser("browser", DueNorthIcons.Browser),
}

@Composable
fun HomeScreen(
    settings: LauncherSettings,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        items(PinnedItem.entries, key = { it.name }) { item ->
            ListRow(
                name = item.label,
                icon = item.icon,
                status = statusFor(item, settings),
                onClick = {
                    if (item == PinnedItem.Music) onOpenNowPlaying() else openDefaultApp(context, item)
                },
            )
        }
    }
}

private fun statusFor(item: PinnedItem, settings: LauncherSettings): String? {
    if (!settings.showStatusLines) return null
    return when (item) {
        PinnedItem.Music -> if (settings.musicOnHome) "now playing" else null
        else -> null
    }
}

/** Builds an "open the default X app" intent. No package names, no permissions. */
private fun intentFor(item: PinnedItem): Intent = when (item) {
    PinnedItem.Phone -> Intent(Intent.ACTION_DIAL)
    PinnedItem.Camera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    PinnedItem.Messages -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
    PinnedItem.Photos -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
    PinnedItem.Browser -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
    PinnedItem.Music -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
}.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun openDefaultApp(context: Context, item: PinnedItem) {
    try {
        context.startActivity(intentFor(item))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "no ${item.label} app installed", Toast.LENGTH_SHORT).show()
    }
}
