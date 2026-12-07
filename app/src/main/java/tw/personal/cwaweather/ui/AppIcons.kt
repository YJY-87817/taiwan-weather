package tw.personal.cwaweather.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Line icons drawn on a 24-unit grid, so the app needs no icon library. Each is drawn in black and
 * takes its color from the `tint` of the Icon that shows it.
 */
internal object AppIcons {
    val Place = stroke("M12 21s-7-6.2-7-11.5A7 7 0 0 1 19 9.5C19 14.8 12 21 12 21z", circle(12f, 9.5f, 2.5f))
    val ExpandMore = stroke("M6 9l6 6 6-6", width = 2f)
    val ExpandLess = stroke("M6 15l6-6 6 6", width = 2f)
    val ChevronRight = stroke("M9 6l6 6-6 6", width = 2f)
    val Back = stroke("M19 12H5M11 6l-6 6 6 6", width = 2f)
    val Close = stroke("M6 6l12 12M18 6L6 18", width = 2f)
    val Star = stroke("M12 3.5l2.6 5.3 5.9.9-4.25 4.1 1 5.8L12 16.9l-5.25 2.7 1-5.8L3.5 9.7l5.9-.9z")
    val StarFilled = filled("M12 3.5l2.6 5.3 5.9.9-4.25 4.1 1 5.8L12 16.9l-5.25 2.7 1-5.8L3.5 9.7l5.9-.9z")
    val Refresh = stroke("M20 12a8 8 0 1 1-2.35-5.65", "M20 4v4.5h-4.5")
    val MyLocation = stroke(circle(12f, 12f, 7f), circle(12f, 12f, 2.5f), "M12 2v3M12 19v3M2 12h3M19 12h3", width = 2f)
    val Search = stroke(circle(11f, 11f, 6.5f), "M16 16l4.5 4.5")
    val Sun = stroke(circle(12f, 12f, 4f), "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val Moon = stroke("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z")
    val Cloud = stroke("M7 18h10a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.1 11 3.5 3.5 0 0 0 7 18z")
    val PartlyCloudy = stroke(
        "M8 3.5v1.2M3 8.5h1.2M4.5 5l.8.8M11.5 5l-.8.8M5.2 11a3.3 3.3 0 0 1 5.9-2.4",
        "M9 20h8.5a3.5 3.5 0 0 0 .4-7A5 5 0 0 0 8.3 14 3 3 0 0 0 9 20z",
    )
    val Rain = stroke("M7 15h10a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.1 8 3.5 3.5 0 0 0 7 15z", "M9 18l-1 2.5M13 18l-1 2.5M17 18l-1 2.5")
    val Humidity = stroke("M12 3.5s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z", width = 2f)
    val Wind = stroke("M3 8h11a3 3 0 1 0-3-3", "M3 12h16a3 3 0 1 1-3 3", "M3 16h7", width = 2f)
    val Umbrella = stroke("M3 12a9 9 0 0 1 18 0z", "M12 12v6.5a2 2 0 0 1-4 0", width = 2f)
    val Gauge = stroke("M4.5 18a9 9 0 1 1 15 0", "M12 13l3.5-4", width = 2f)

    /** Points north; rotate it by the bearing the wind blows towards. */
    val Arrow = filled("M12 3l6 17-6-4-6 4z")
    val Warning = stroke("M12 4L2.5 20h19z", "M12 10v4.5M12 17.2v.3")
    val Error = stroke(circle(12f, 12f, 9f), "M12 7.5v5.5M12 16.2v.3", width = 2f)
    val Info = stroke(circle(12f, 12f, 9f), "M12 11v5.5M12 7.8v.3", width = 2f)
    val Offline = stroke("M3 3l18 18", "M8.5 16.5a5 5 0 0 1 7 0", "M5 12.9a10 10 0 0 1 5-2.7M14.5 10.4a10 10 0 0 1 4.5 2.5", "M12 20h.01")
    val List = stroke("M9 6h11M9 12h11M9 18h11", "M4.5 6h.01M4.5 12h.01M4.5 18h.01", width = 2f)
    val Bell = stroke("M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15z", "M10 20.5a2 2 0 0 0 4 0")
    val Key = stroke(circle(8f, 15f, 4f), "M11 12l8.5-8.5M16 7l2.5 2.5M14 9l2 2")
    val Visibility = stroke("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", circle(12f, 12f, 3f))
    val VisibilityOff = stroke("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", circle(12f, 12f, 3f), "M4 4l16 16")
    val Shield = stroke("M12 3l7.5 3v5.5c0 4.6-3.2 8.3-7.5 9.5-4.3-1.2-7.5-4.9-7.5-9.5V6z", "M9 12l2.2 2.2L15.5 10")
    val OpenInNew = stroke("M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5", width = 2f)
}

/** A circle as SVG path data, since path data has no circle command. */
private fun circle(cx: Float, cy: Float, r: Float): String =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

private fun builder() = ImageVector.Builder(
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
)

private fun stroke(vararg paths: String, width: Float = 1.8f): ImageVector = builder().apply {
    paths.forEach { data ->
        addPath(
            pathData = addPathNodes(data),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}.build()

private fun filled(path: String): ImageVector = builder().apply {
    addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
}.build()
