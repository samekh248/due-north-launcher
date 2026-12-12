package app.duenorth.launcher.feature.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.data.status.NowPlaying

/**
 * The cover of whatever is playing, as an image Compose can draw, or null.
 *
 *   Due North's player → loaded from the music file (ArtworkLoader, cached)
 *   another app        → the picture it published with the song
 *
 * A cover already in the cache shows on the first frame; otherwise it loads
 * off the main thread and appears a moment later.
 */
@Composable
fun rememberNowPlayingArt(playing: NowPlaying?, sizePx: Int): ImageBitmap? {
    val loader = appContainer().artwork
    val key = playing?.artworkKey
    val published = playing?.art
    val art by produceState(
        initialValue = key?.let { loader.cached(it, sizePx)?.asImageBitmap() } ?: published?.asImageBitmap(),
        key1 = key,
        key2 = published,
        key3 = sizePx,
    ) {
        // Keys changed (a new song): drop the old cover first, so it never lingers.
        value = key?.let { loader.cached(it, sizePx)?.asImageBitmap() } ?: published?.asImageBitmap()
        value = when {
            key != null -> loader.loadPatiently(key, sizePx)?.asImageBitmap()
            published != null -> published.asImageBitmap()
            else -> null
        }
    }
    return art
}
