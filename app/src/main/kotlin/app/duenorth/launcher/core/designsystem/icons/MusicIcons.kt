package app.duenorth.launcher.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Extra line icons for the music screens, same rules as [DueNorthIcons]:
 * 24-unit grid, round caps, 1.4 stroke (2.0 for controls). Play, pause,
 * previous and next live in DueNorthIcons.
 */
object MusicIcons {
    val Shuffle by lazy {
        icon("shuffle", "M3 7h3c5 0 7 10 12 10h3", "M3 17h3c2 0 3.5-1.6 4.8-3.6", "M13.2 9.6C14.5 8.2 16 7 18 7h3", "M18 4l3 3-3 3", "M18 14l3 3-3 3")
    }
    val Plus by lazy { icon("plus", "M12 5v14", "M5 12h14") }
    val Folder by lazy { icon("folder", "M3 6h6l2 2h10v11H3z") }
    /** A phone-shaped remote: "use my music app". */
    val Remote by lazy { icon("remote", "M8 3h8v18H8z", "M12 7v2", "M10 13h4", "M10 16h4") }
    /** Two bars: the drag handle on queue rows. */
    val Grip by lazy { icon("grip", "M5 9h14", "M5 15h14") }
    /** Three bars of an equaliser: marks the song that's playing. */
    val Playing by lazy { icon("playing", "M5 20v-8", "M12 20V5", "M19 20v-5", stroke = 2.4f) }
}

private fun icon(name: String, vararg paths: String, stroke: Float = 1.4f): ImageVector =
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
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
