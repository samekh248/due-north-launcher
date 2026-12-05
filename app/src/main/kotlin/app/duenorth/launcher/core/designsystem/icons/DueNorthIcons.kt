package app.duenorth.launcher.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Due North's original thin line icons (spec "Iconography"):
 * 24-unit grid, 1.4 stroke, round caps and joins, drawn at 28dp.
 *
 * Each icon is written as SVG path strings, so you can paste a path into any
 * SVG viewer to see or tweak it. `by lazy` builds each icon once, on first use.
 * Colour is applied at draw time by the `LineIcon` component (tint).
 */
object DueNorthIcons {
    val Music by lazy {
        lineIcon("music", "M9 18V5l11-2v13", "M9 18a3 3 0 1 1-6 0a3 3 0 1 1 6 0", "M20 16a3 3 0 1 1-6 0a3 3 0 1 1 6 0")
    }
    val Phone by lazy {
        lineIcon("phone", "M5 4h3l2 5-2.5 1.5a11 11 0 0 0 6 6L15 14l5 2v3a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z")
    }
    val Messages by lazy { lineIcon("messages", "M4 5h16v11H9l-5 4z", "M8 9.5h8", "M8 12.5h5") }
    val Camera by lazy {
        lineIcon("camera", "M3 8h4l2-3h6l2 3h4v11H3z", "M15.5 13a3.5 3.5 0 1 1-7 0a3.5 3.5 0 1 1 7 0")
    }
    val Photos by lazy {
        lineIcon("photos", "M3 5h18v14H3z", "M3 16l5-5 4 4 3-3 6 6", "M17.5 9a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0")
    }
    val Browser by lazy {
        lineIcon("browser", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0", "M3 12h18", "M12 3c3 3.5 3 14.5 0 18", "M12 3c-3 3.5-3 14.5 0 18")
    }
    val Search by lazy { lineIcon("search", "M17 10.5a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0", "M15.5 15.5L20 20") }
    val Settings by lazy {
        lineIcon(
            "settings",
            "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0",
            "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1",
        )
    }
    /** Drawn inside the 50dp circle of the all-apps button. Rotated 180° it means "back". */
    val ArrowRight by lazy { lineIcon("arrow", "M6 12h12", "M13 7l5 5-5 5") }
    val Home by lazy { lineIcon("home", "M4 11l8-7 8 7", "M6 9.5V20h12V9.5") }
    val Look by lazy {
        lineIcon("look", "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z", "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0")
    }
    val Privacy by lazy { lineIcon("privacy", "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z", "M9 12l2 2 4-4") }
    val Accessibility by lazy {
        lineIcon("accessibility", "M13.5 5a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0", "M5 9l7 1.5L19 9", "M12 10.5V15l-3 6", "M12 15l3 6")
    }
    val About by lazy { lineIcon("about", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0", "M12 11v6", "M12 7.5v.01") }
}

private fun lineIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        paths.forEach { d ->
            addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black), // replaced by the tint when drawn
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
