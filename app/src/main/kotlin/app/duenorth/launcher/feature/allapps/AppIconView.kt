package app.duenorth.launcher.feature.allapps

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.data.apps.AppIcon
import app.duenorth.launcher.data.apps.LaunchableApp

/**
 * An app's icon in the all apps list and the settings pickers: its normal
 * colours, cut to a squircle (see AppIconLoader). Until it loads, the space
 * stays empty so the name never jumps sideways.
 */
@Composable
fun AppIconView(
    app: LaunchableApp,
    size: Dp = DueNorthLayout.AppIcon,
) {
    val loader = appContainer().appIcons
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    // key(): when this spot shows a different app, start over (produceState's
    // initial value is only used the first time, so it would keep the old icon).
    // loader.version: an app was updated, so its icon may have changed too.
    val icon by key(app.key, sizePx, loader.version) {
        produceState<AppIcon?>(initialValue = loader.cached(app, sizePx)) {
            if (value == null) value = loader.load(app, sizePx)
        }
    }
    Box(Modifier.size(size)) {
        icon?.let {
            Image(
                bitmap = it.image,
                contentDescription = null, // decorative: the name says which app it is
                modifier = Modifier.size(size),
            )
        }
    }
}
