package io.github.paixent.gymtracker.core.gymengine.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ein Pfad aus geraden Strecken, alle Umrisse zusammen. Wird für jede Fläche geleert und neu befüllt, damit pro Bild nichts angelegt wird.
 * Ein [Pen] darf den Inhalt nur während seines Aufrufs lesen.
 */
class Contours {
    /** x und y abwechselnd, gültig bis zum Doppelten von [pointCount]. */
    var xy = FloatArray(256)
        private set

    /** Nummer des ersten Punkts nach jedem Umriss, gültig bis [contourCount]. */
    var ends = IntArray(16)
        private set

    var pointCount = 0
        private set

    var contourCount = 0
        private set

    val isEmpty: Boolean get() = contourCount == 0

    fun clear() {
        pointCount = 0
        contourCount = 0
    }

    fun point(x: Float, y: Float) {
        val i = 2 * pointCount
        if (i + 2 > xy.size) xy = xy.copyOf(xy.size * 2)
        xy[i] = x
        xy[i + 1] = y
        pointCount++
    }

    /** Beendet den Umriss, der mit den letzten [point] begonnen hat. */
    fun endContour() {
        val start = if (contourCount == 0) 0 else ends[contourCount - 1]
        if (pointCount == start) return
        if (contourCount == ends.size) ends = ends.copyOf(ends.size * 2)
        ends[contourCount++] = pointCount
    }

    /** Ellipse als Vieleck, fein genug, dass man die Ecken nicht sieht. */
    fun ellipse(centerX: Float, centerY: Float, radiusX: Float, radiusY: Float) {
        val corners = (8 + maxOf(radiusX, radiusY).toInt() / 2).coerceIn(12, 64)
        for (i in 0 until corners) {
            val t = 2 * PI * i / corners
            point(centerX + radiusX * cos(t).toFloat(), centerY + radiusY * sin(t).toFloat())
        }
        endContour()
    }

    fun rectangle(left: Float, top: Float, right: Float, bottom: Float) {
        point(left, top)
        point(right, top)
        point(right, bottom)
        point(left, bottom)
        endContour()
    }
}
