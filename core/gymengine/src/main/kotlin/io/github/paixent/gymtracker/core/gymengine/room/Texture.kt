package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.box
import io.github.paixent.gymtracker.core.gymengine.geometry.corners
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import io.github.paixent.gymtracker.core.gymengine.geometry.insideOrNull
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Eine ebene Fläche im Raum mit eigenen Koordinaten, zum Beispiel eine Wand. Was darüber hinausragt, wird abgeschnitten.
 * Alle Muster kommen aus Zufallszahlen mit festem Startwert, deshalb sieht ein Raum immer gleich aus.
 */
internal class Surface(
    private val painter: FlatPainter,
    private val target: Drawing,
    private val x0: Double,
    private val y0: Double,
    private val x1: Double,
    private val y1: Double,
    private val toRoom: (Double, Double) -> Vec3,
) {
    fun paint(shape: Outline, color: Int, alpha: Double = 1.0) {
        val p = shape.insideOrNull(x0, y0, x1, y1) ?: return
        target.polygon(onScreen(p), color, alpha)
    }

    fun rectangle(x0: Double, y0: Double, x1: Double, y1: Double, color: Int, alpha: Double = 1.0) = paint(box(x0, y0, x1, y1), color, alpha)

    /** Mehrere Umrisse als eine Fläche, gegenläufige sind Löcher. */
    fun paintWithHoles(shapes: List<Outline>, color: Int, alpha: Double) =
        target.polygons(shapes.mapNotNull { it.insideOrNull(x0, y0, x1, y1) }.map(::onScreen), color, alpha)

    private fun onScreen(p: Outline): Outline = outline(p.corners) {
        val q = toRoom(p[2 * it], p[2 * it + 1])
        painter.screenX(q) to painter.screenY(q)
    }
}

/** Nimmt eine Form mit Farbe und Deckkraft entgegen. */
internal typealias Brush = (Outline, Int, Double) -> Unit

/** So oft läuft eine Schleife, die unterhalb von [limit] zählt. */
internal fun times(limit: Double): Int = ceil(limit).toInt()

/** Unregelmäßiger Fleck. [jitter] 0 ist eine glatte Ellipse. */
internal fun blob(r: SeededRandom, x: Double, y: Double, radiusX: Double, radiusY: Double, corners: Int = 9, jitter: Double = 0.35): Outline =
    outline(corners) { i ->
        val t = i / corners.toDouble() * 6.2832
        val k = 1 - jitter + r.next() * jitter * 1.6
        x + cos(t) * radiusX * k to y + sin(t) * radiusY * k
    }

/** Vieleck mit [corners] Ecken im Abstand von [step] im Bogenmaß. Nicht ganz geschlossen gerechnet, wie in der Simulation. */
internal fun disc(x: Double, y: Double, radius: Double, corners: Int, step: Double): Outline =
    outline(corners) { x + radius * cos(it * step) to y + radius * sin(it * step) }

/** Riss, der sich verzweigt und zum Ende hin dünner wird. Jeder Ast ist ein Umriss in [out]. */
internal fun crack(
    r: SeededRandom, x: Double, y: Double, direction: Double, length: Double, width: Double, out: MutableList<Outline>, isBranch: Boolean = false,
) {
    var px = x
    var py = y
    var a = direction
    val n = max(3, Math.round(length / 0.13).toInt())
    val leftSide = ArrayList<Double>()
    val rightSide = ArrayList<Pair<Double, Double>>()
    for (i in 0..n) {
        val t = width * (1 - i / n.toDouble()) * 0.5 + 0.0015
        val nx = -sin(a)
        val ny = cos(a)
        leftSide += px + nx * t
        leftSide += py + ny * t
        rightSide += px - nx * t to py - ny * t
        a += (r.next() - 0.5) * 1.3
        val step = length / n * (0.7 + r.next() * 0.6)
        if (!isBranch && i > 1 && r.next() < 0.22) {
            val turn = (if (r.next() < 0.5) 1 else -1) * (0.6 + r.next() * 0.5)
            crack(r, px, py, a + turn, length * 0.4, width * 0.7, out, isBranch = true)
        }
        px += cos(a) * step
        py += sin(a) * step
    }
    for ((bx, by) in rightSide.asReversed()) {
        leftSide += bx
        leftSide += by
    }
    out += leftSide.toDoubleArray()
}

internal val MOULD_COLORS = intArrayOf(0x2B3B1D, 0x3A4E26, 0x1C2915, 0x4E6636, 0x334623)

/** Schimmel entlang einer Linie, in der Mitte dicht und nach außen in einzelne Punkte aufgelöst. */
internal class Mould(
    val count: Int = 60,
    val width: Double = 0.3,
    val alpha: Double = 0.55,
    val size: Double = 0.045,
    val base: Double = 0.3,
    /** Unter 1 wird der Streifen flacher. */
    val flatness: Double = 1.0,
) {
    /** [line] gibt zu einer Zahl von 0 bis 1 einen Punkt der Linie. */
    fun paint(brush: Brush, r: SeededRandom, line: (Double) -> Pair<Double, Double>) {
        if (base > 0) {
            repeat(times(count / 14.0)) {
                val (x, y) = line(r.next())
                val patch = blob(
                    r,
                    x + (r.next() - 0.5) * width * 0.6,
                    y + (r.next() - 0.5) * width * 0.6 * flatness,
                    width * (0.5 + r.next() * 0.5),
                    width * (0.4 + r.next() * 0.4) * flatness,
                    11,
                    0.4,
                )
                brush(patch, MOULD_COLORS[2], base * 0.55)
            }
        }
        repeat(count) {
            val (x, y) = line(r.next())
            val g = (r.next() + r.next() + r.next() - 1.5) / 1.5
            val h = (r.next() + r.next() + r.next() - 1.5) / 1.5
            val d = sqrt(g * g + h * h)
            val k = size * (1.25 - d) * (0.5 + r.next() * 0.9)
            if (k < 0.008) return@repeat
            val spot = blob(r, x + g * width, y + h * width * flatness, k, k * (0.7 + r.next() * 0.4), if (k > 0.03) 7 else 5, 0.4)
            brush(spot, MOULD_COLORS[r.nextInt(5)], alpha * (1.1 - d * 0.5) * (0.6 + r.next() * 0.5))
        }
    }
}

/** Strich einer Sprühdose oder Kreide durch [points], ein flaches Stück je Abschnitt. */
internal fun stroke(points: Outline, width: Double, color: Int, alpha: Double, brush: Brush) {
    for (i in 1 until points.corners) {
        val x = points[2 * i - 2]
        val y = points[2 * i - 1]
        val u = points[2 * i]
        val v = points[2 * i + 1]
        val l = distance(u, v, x, y).let { if (it == 0.0) 1.0 else it }
        val ex = (u - x) / l * width * 0.4
        val ey = (v - y) / l * width * 0.4
        val nx = (y - v) / l * width * 0.5
        val ny = (u - x) / l * width * 0.5
        brush(outline(x - ex + nx, y - ey + ny, u + ex + nx, v + ey + ny, u + ex - nx, v + ey - ny, x - ex - nx, y - ey - ny), color, alpha)
    }
}

/** Kreisbogen aus [parts] geraden Stücken. */
internal fun arc(x: Double, y: Double, radius: Double, from: Double, to: Double, parts: Int): Outline =
    outline(parts + 1) { x + radius * cos(from + (to - from) * it / parts) to y + radius * sin(from + (to - from) * it / parts) }

