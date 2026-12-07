package app.duenorth.launcher.feature.music

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.DueNorthIcons
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.data.music.plex.PlexState

/**
 * First run (or access lost): where does your music live?
 *
 *   allow music files   Android's music index. One permission prompt;
 *                       finds everything, updates by itself.
 *   sign in to plex     Your Plex server's music, streamed or downloaded.
 *                       Sign-in happens on plex.tv in a browser tab.
 *   use my music app    Opens your usual music app instead.
 */
@Composable
fun MusicFirstRun(accessLost: Boolean, modifier: Modifier = Modifier) {
    val library = appContainer().musicLibrary
    val plex = appContainer().plex
    val plexState by plex.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = DueNorthTheme.colors
    val type = DueNorthTheme.type
    val entrance = rememberEntrance()

    // Set when Android refused the permission without showing a dialog
    // (the user said "don't ask again"): offer Android settings instead.
    var denied by rememberSaveable { mutableStateOf(false) }

    // Activity Result API: the modern way to ask for a permission and get
    // the answer back in a callback.
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        library.useMusicFiles()
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DueNorthLayout.ContentPadding, vertical = DueNorthLayout.ContentPaddingTop),
        // One-handed: the choices sit low, within thumb reach.
        verticalArrangement = if (DueNorthTheme.hand.oneHanded) Arrangement.Bottom else Arrangement.Top,
        horizontalAlignment = Alignment.Start,
    ) {
        Column(Modifier.padding(horizontal = DueNorthLayout.RowInset).entrance(entrance, 0)) {
            Text(
                text = if (accessLost) "due north can't see your music right now" else "your music, on this phone",
                style = DueNorthTheme.type.section,
                color = colors.text,
            )
            Spacer(Modifier.height(MusicLayout.FirstRunTextGap))
            Text(
                text = "due north plays the songs saved on your phone, and music from your plex server if you have one.",
                style = type.status,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(MusicLayout.FirstRunChoicesGap))
        ListRow(
            name = "allow music files",
            icon = DueNorthIcons.Music,
            status = if (denied) "android said no · tap to open its settings" else "android asks once · finds every song",
            onClick = {
                if (denied) openAppSettings(context) else askPermission.launch(Manifest.permission.READ_MEDIA_AUDIO)
            },
            modifier = Modifier.entrance(entrance, 1),
        )
        val signingIn = plexState == PlexState.SigningIn
        ListRow(
            name = "sign in to plex",
            icon = MusicIcons.Server,
            status = if (signingIn) "finish in the browser tab · tap to cancel" else "stream and download from your plex server",
            onClick = { if (signingIn) plex.cancelSignIn() else plex.signIn(context) },
            modifier = Modifier.entrance(entrance, 2),
        )
        ListRow(
            name = "use my music app",
            icon = MusicIcons.Remote,
            status = "opens your usual player instead",
            onClick = { openMusicApp(context) },
            modifier = Modifier.entrance(entrance, 3),
        )
    }
}

private fun openAppSettings(context: android.content.Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
}

fun openMusicApp(context: android.content.Context) {
    val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
}
