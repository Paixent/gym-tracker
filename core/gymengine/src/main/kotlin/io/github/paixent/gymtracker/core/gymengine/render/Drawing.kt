package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.corners

/** Eine Liste fertig gerechneter Vielecke, einmal gebaut und beliebig oft skaliert gemalt. Verläufe liegen über allen Vielecken. */
internal class Drawing {
    private var points = FloatArray(1024)
    private var pointCount = 0
    private var contourEnds = IntArray(128)
    private var contourCount = 0
    private var shapeEnds = IntArray(128)
    private var colors = IntArray(128)
    private var alphas = FloatArray(128)
    private val glows = ArrayList<Glow>()

    var shapeCount = 0
        private set

    val isEmpty: Boolean get() = shapeCount == 0 && glows.isEmpty()

    fun polygon(outline: Outline, color: Int, alpha: Double = 1.0) {
        addContour(outline)
        endShape(color, alpha)
    }

    /** Mehrere Umrisse als eine Fläche. */
    fun polygons(outlines: List<Outline>, color: Int, alpha: Double = 1.0) {
        outlines.forEach(::addContour)
        endShape(color, alpha)
    }

    fun glow(glow: Glow) {
        glows += glow
    }

    private fun addContour(outline: Outline) {
        while (points.size < 2 * (pointCount + outline.corners)) points = points.copyOf(points.size * 2)
        for (i in outline.indices) points[2 * pointCount + i] = outline[i].toFloat()
        pointCount += outline.corners
        if (contourCount == contourEnds.size) contourEnds = contourEnds.copyOf(contourCount * 2)
        contourEnds[contourCount++] = pointCount
    }

    private fun endShape(color: Int, alpha: Double) {
        if (shapeCount == colors.size) {
            shapeEnds = shapeEnds.copyOf(shapeCount * 2)
            colors = colors.copyOf(shapeCount * 2)
            alphas = alphas.copyOf(shapeCount * 2)
        }
        colors[shapeCount] = color
        alphas[shapeCount] = alpha.coerceAtMost(1.0).toFloat()
        shapeEnds[shapeCount++] = contourCount
    }

    /** Malt alles um [scale] vergrößert, der Nullpunkt liegt bei ([x], [y]). [path] ist der wiederverwendete Puffer. */
    fun paint(pen: Pen, path: Contours, scale: Float, x: Float, y: Float, alpha: Float = 1f) {
        var point = 0
        var contour = 0
        for (s in 0 until shapeCount) {
            path.clear()
            while (contour < shapeEnds[s]) {
                while (point < contourEnds[contour]) {
                    path.point(points[2 * point] * scale + x, points[2 * point + 1] * scale + y)
                    point++
                }
                path.endContour()
                contour++
            }
            pen.fill(path, colors[s], alphas[s] * alpha)
        }
        for (g in glows) pen.glow(g.scaled(scale, x, y))
    }
}

private fun Glow.scaled(scale: Float, x: Float, y: Float): Glow {
    val area = inside?.let { from ->
        Contours().also { to ->
            var start = 0
            for (c in 0 until from.contourCount) {
                for (i in start until from.ends[c]) to.point(from.xy[2 * i] * scale + x, from.xy[2 * i + 1] * scale + y)
                to.endContour()
                start = from.ends[c]
            }
        }
    }
    return Glow(centerX * scale + x, centerY * scale + y, radiusX * scale, radiusY * scale, offsets, colors, alphas, area)
}
