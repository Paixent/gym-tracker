package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Alle Symbole der App auf einem Raster von 24 x 24: [lines] als feine Linien, [solid] als Fläche. */
enum class GymIcon(private val lines: String = "", private val solid: String = "") {
    HANTEL(solid = "M6 4.5h3.6v15H6zM14.4 4.5H18v15h-3.6zM2.3 8h2.6v8H2.3zM19.1 8h2.6v8h-2.6zM9.6 10.8h4.8v2.4H9.6z"),
    PLAN("M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 9.8h16M8.5 2.8v4M15.5 2.8v4M8 13.8h3M8 16.8h6"),
    VERLAUF("M4 3.5V20h17M7.5 15.5l4-4.5 3.2 2.8L20 7"),
    GYM("M4 10 12 4l8 6v10H4zM9.5 20v-6h5v6"),
    LINKS("M14.5 5.5l-6.5 6.5 6.5 6.5"),
    RECHTS("M9.5 5.5l6.5 6.5-6.5 6.5"),
    RUNTER("M6 9l6 6 6-6"),
    HOCH("M6 15l6-6 6 6"),
    HAKEN("M4.5 12.5l5 5L20 6.5"),
    PLUS("M12 4.5v15M4.5 12h15"),
    MINUS("M4.5 12h15"),
    KREUZ("M6 6l12 12M18 6L6 18"),
    SUCHE("M4.5 10.5a6 6 0 1 0 12 0a6 6 0 1 0-12 0M15 15l6 6"),
    ZAHNRAD(gear()),
    STIFT("M4 20l1-4.5L16 4.5 19.5 8 8.5 19zM13.5 7l3.5 3.5"),
    TAUSCHEN("M4 8.5h14M14 4l4.5 4.5L14 13M20 15.5H6M10 11l-4.5 4.5L10 20"),
    EIMER("M4.5 7h15M9 7V4h6v3M6.5 7l1 13h9l1-13M10.5 11v5.5M13.5 11v5.5"),
    COIN("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M8.8 12a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0-6.4 0"),
    MEHR(solid = "M5 10.2a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM12 10.2a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM19 10.2a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6z"),
    ORT("M12 21c4.5-5 7-8.3 7-11.3A7 7 0 0 0 5 9.7C5 12.7 7.5 16 12 21zM9.5 9.7a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0"),
    MUSIK("M9 18V5.5l10-2V16M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M14 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0"),
    ORDEN("M6.5 14.5a5.5 5.5 0 1 0 11 0a5.5 5.5 0 1 0-11 0M8.7 9.8L6 3h12l-2.7 6.8M12 12.5v4"),
    HERZ("M12 20C6.5 15.8 3.5 12.8 3.5 9.2A4.7 4.7 0 0 1 12 6.5a4.7 4.7 0 0 1 8.5 2.7c0 3.6-3 6.6-8.5 10.8z"),
    SCHUH("M3 16.5v-6c1.5 1 3.5 .8 4.5-1l1-1.8 4.5 4.3 5 1.7c1.6 .5 3 1.3 3 2.8zM3 16.5V19h18v-2.5M10 11.3l1.6-1.6M12.3 13l1.6-1.6"),
    WAAGE("M5 4h14a1.5 1.5 0 0 1 1.5 1.5v13a1.5 1.5 0 0 1-1.5 1.5H5a1.5 1.5 0 0 1-1.5-1.5v-13A1.5 1.5 0 0 1 5 4zM7.3 11a5 5 0 0 1 9.4 0zM12 11l1.8-2.6"),
    HAMMER("M13.5 9.5L5 18l2.5 2.5L16 12M11 6l4-3 6.5 6.5-3 2.5-2-1.5-2 .5-3-3z"),
    LISTE("M4 6h16M4 12h16M4 18h16"),
    DREHEN("M19 12a7 7 0 1 1-2.2-5.1M17.5 2.8v4.6H13"),
    KISTE("M4 8l8-4 8 4v8.5l-8 4-8-4zM4 8l8 4 8-4M12 12v8.5"),
    ZIEL("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0M12 1.5v4M12 18.5v4M1.5 12h4M18.5 12h4"),
    ROLLE("M4 4h13v6H4zM17 7h3v6h-8v3M10 16h4v5h-4z"),
    FLAECHE("M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5"),
    ;

    internal val linePath: Path? by lazy { lines.toPath() }
    internal val solidPath: Path? by lazy { solid.toPath() }
}

private fun String.toPath(): Path? = if (isEmpty()) null else PathParser().parsePathString(this).toPath()

private fun gear(): String {
    val text = StringBuilder()
    for (tooth in 0 until 8) for ((offset, radius) in listOf(-0.26 to 7.0, -0.19 to 9.9, 0.19 to 9.9, 0.26 to 7.0)) {
        val angle = tooth / 8.0 * 2 * PI + offset
        text.append(if (text.isEmpty()) 'M' else 'L').append(12 + cos(angle) * radius).append(' ').append(12 + sin(angle) * radius)
    }
    return text.append("ZM9.1 12a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0-5.8 0").toString()
}

/** [label] liest TalkBack vor. Ohne ist das Symbol nur Schmuck. */
@Composable
fun Icon(icon: GymIcon, modifier: Modifier = Modifier, size: Dp = 24.dp, stroke: Float = 2.25f, color: Color = Color.Unspecified, label: String? = null) {
    val ink = color.takeOrElse { LocalInk.current }
    val described = if (label == null) modifier else modifier.semantics {
        contentDescription = label
        role = Role.Image
    }
    Spacer(described.size(size).iconPaint(icon, ink, stroke))
}

internal fun Modifier.iconPaint(icon: GymIcon, color: Color, stroke: Float) = drawWithCache {
    val scale = size.width / 24f
    val matrix = Matrix().apply { scale(scale, scale) }
    fun scaled(path: Path?) = path?.let { source -> Path().apply { addPath(source); transform(matrix) } }
    val lines = scaled(icon.linePath)
    val solid = scaled(icon.solidPath)
    val pen = Stroke(stroke * scale)
    onDrawBehind {
        lines?.let { drawPath(it, color, style = pen) }
        solid?.let { drawPath(it, color) }
    }
}
