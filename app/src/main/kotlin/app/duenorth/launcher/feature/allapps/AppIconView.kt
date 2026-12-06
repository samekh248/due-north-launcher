package app.duenorth.launcher.feature.allapps

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.data.apps.AppIcon
import app.duenorth.launcher.data.apps.LaunchableApp

/**
 * An app's icon in the all apps list, kept neutral like every other icon in
 * Due North: a one-colour icon is tinted with the text colour, a full-colour
 * one is drawn in greyscale. Until it loads, the space stays empty so the
 * name never jumps sideways.
 */
@Composable
fun AppIconView(
    app: LaunchableApp,
    /** All apps uses 32dp; home's pinned apps use the 28dp line-icon size so names line up with built-in rows. */
    size: Dp = DueNorthLayout.AppIcon,
) {
    val loader = appContainer().appIcons
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<AppIcon?>(initialValue = loader.cached(app, sizePx), app.key, sizePx) {
        if (value == null) value = loader.load(app, sizePx)
    }
    val tint = DueNorthTheme.colors.text
    val greyscale = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    Box(Modifier.size(size)) {
        icon?.let {
            Image(
                bitmap = it.image,
                contentDescription = null, // decorative: the name says which app it is
                colorFilter = if (it.monochrome) ColorFilter.tint(tint) else greyscale,
                modifier = Modifier.size(size),
            )
        }
    }
}
