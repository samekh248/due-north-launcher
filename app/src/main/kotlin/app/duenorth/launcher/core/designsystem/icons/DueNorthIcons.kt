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
 * 24-unit grid, 1.4 stroke, round caps and joins, drawn at 28dp. The bottom
 * bar, arrow and player controls use a 2.0 stroke at 20–22dp (as in the mockups).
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
    val Calendar by lazy { lineIcon("calendar", "M4 6h16v14H4z", "M4 10h16", "M8 3v5", "M16 3v5") }
    val Maps by lazy {
        lineIcon("maps", "M12 21s-7-6.5-7-12a7 7 0 0 1 14 0c0 5.5-7 12-7 12z", "M14.5 9a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0")
    }

    /**
     * Four outlined boxes in a 2×2 grid: every app you pin to home gets this one
     * mark, so pinned rows stay as calm as the built-in ones (the name says which app).
     */
    val PinnedApp by lazy {
        lineIcon("pinned app", "M4 4h6v6H4z", "M14 4h6v6h-6z", "M4 14h6v6H4z", "M14 14h6v6h-6z")
    }

    /** A gear (the settings row on home). */
    /** A plus: an empty quick access spot, tap to add an app. */
    val Plus by lazy { lineIcon("plus", "M12 5v14", "M5 12h14") }
    val Settings by lazy {
        lineIcon(
            "settings",
            "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0",
            "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1",
        )
    }

    // ── Controls: a heavier 2.0 stroke (mockup). ──
    /** Drawn inside the 50dp circle of the all-apps button. Rotated 180° it means "back". */
    /** Home's messages row with several messengers: points down, flips up while they're unfolded. */
    val ChevronDown by lazy { lineIcon("chevron", "M6 9l6 6 6-6", stroke = BOLD) }
    /** Move up (settings › home › messaging apps). */
    val ArrowUp by lazy { lineIcon("arrow up", "M12 19V5", "M6 11l6-6 6 6", stroke = BOLD) }
    val ArrowRight by lazy { lineIcon("arrow", "M5 12h14", "M13 6l6 6-6 6", stroke = BOLD) }
    val Play by lazy { lineIcon("play", "M7 4l13 8-13 8V4z", stroke = BOLD) }
    val Pause by lazy { lineIcon("pause", "M8 5v14", "M16 5v14", stroke = BOLD) }
    val Previous by lazy { lineIcon("previous", "M18 5L8 12l10 7V5z", "M6 5v14", stroke = BOLD) }
    val Next by lazy { lineIcon("next", "M6 5l10 7-10 7V5z", "M18 5v14", stroke = BOLD) }
    /** settings › modes: three dots, like the ones at the top of home. */
    val Modes by lazy {
        lineIcon("modes", "M7.5 12a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0", "M14.5 12a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0", "M21.5 12a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0")
    }
    /** The workout timer on home: a stopwatch. */
    val Timer by lazy {
        lineIcon("timer", "M20 13a8 8 0 1 1-16 0a8 8 0 1 1 16 0", "M12 9v4", "M10 2h4", "M18.5 5.5L20 4", stroke = THIN)
    }
    /** Close (×) on the timer screens. */
    val Close by lazy { lineIcon("close", "M6 6l12 12", "M18 6L6 18", stroke = BOLD) }
    val Home by lazy { lineIcon("home", "M4 11l8-7 8 7v9h-5v-6h-6v6H4z") }
    /** A palette (settings › look). */
    val Look by lazy {
        lineIcon(
            "look",
            "M12 3a9 9 0 1 0 0 18c1.5 0 2-1 2-2s-1-1.5-1-2.5 1-1.5 2-1.5h2a4 4 0 0 0 4-4c0-4.4-4-8-9-8",
            "M8.5 10a1 1 0 1 1-2 0a1 1 0 1 1 2 0",
            "M12 6.5a1 1 0 1 1-2 0a1 1 0 1 1 2 0",
            "M17 7.5a1 1 0 1 1-2 0a1 1 0 1 1 2 0",
        )
    }
    val Privacy by lazy { lineIcon("privacy", "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z", "M9 12l2 2 4-4") }
    val Accessibility by lazy {
        lineIcon("accessibility", "M13.5 5a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0", "M5 9l7 1.5L19 9", "M12 10.5V15l-3 6", "M12 15l3 6")
    }
    val About by lazy { lineIcon("about", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0", "M12 11v6", "M12 7.5v.01") }
}

private const val THIN = 1.4f
private const val BOLD = 2f

private fun lineIcon(name: String, vararg paths: String, stroke: Float = THIN): ImageVector =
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
