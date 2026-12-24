package io.github.paixent.gymtracker.core.gymengine.geometry

import kotlin.math.abs
import kotlin.math.min

/** Vieleck in der Ebene als x0, y0, x1, y1, ... Nur zum einmaligen Bauen, nicht für die Bildschleife. */
internal typealias Outline = DoubleArray

internal fun outline(vararg xy: Double): Outline = xy

internal fun box(x0: Double, y0: Double, x1: Double, y1: Double): Outline = outline(x0, y0, x1, y0, x1, y1, x0, y1)

internal inline fun outline(points: Int, point: (Int) -> Pair<Double, Double>): Outline {
    val out = DoubleArray(points * 2)
    for (i in 0 until points) {
        val (x, y) = point(i)
        out[2 * i] = x
        out[2 * i + 1] = y
    }
    return out
}

internal val Outline.corners: Int get() = size / 2

internal inline fun Outline.mapPoints(f: (x: Double, y: Double) -> Pair<Double, Double>): Outline =
    outline(corners) { f(this[2 * it], this[2 * it + 1]) }

internal fun Outline.reversedOutline(): Outline {
    val n = corners
    return outline(n) { this[2 * (n - 1 - it)] to this[2 * (n - 1 - it) + 1] }
}

/** Fläche mit Vorzeichen nach Umlaufrichtung. */
internal fun Outline.signedArea(): Double {
    var s = 0.0
    val n = corners
    for (i in 0 until n) {
        val j = (i + 1) % n
        s += this[2 * i] * this[2 * j + 1] - this[2 * j] * this[2 * i + 1]
    }
    return s / 2
}

private class PointList {
    var xy = DoubleArray(32)
    var size = 0

    fun add(x: Double, y: Double) {
        if (2 * size + 2 > xy.size) xy = xy.copyOf(xy.size * 2)
        xy[2 * size] = x
        xy[2 * size + 1] = y
        size++
    }

    fun toOutline(): Outline = xy.copyOf(2 * size)
}

/** Schneidet alles außerhalb des Rechtecks ab. */
internal fun Outline.clippedTo(x0: Double, y0: Double, x1: Double, y1: Double): Outline =
    clipped(0, x0, false).clipped(0, x1, true).clipped(1, y0, false).clipped(1, y1, true)

/** Wie [clippedTo], aber null, wenn nichts übrig bleibt. */
internal fun Outline.insideOrNull(x0: Double, y0: Double, x1: Double, y1: Double): Outline? =
    clippedTo(x0, y0, x1, y1).takeIf { it.corners > 2 }

private fun Outline.clipped(axis: Int, limit: Double, keepLess: Boolean): Outline {
    val out = PointList()
    val n = corners
    for (i in 0 until n) {
        val j = (i + 1) % n
        val a = this[2 * i + axis]
        val b = this[2 * j + axis]
        val aIn = if (keepLess) a <= limit else a >= limit
        val bIn = if (keepLess) b <= limit else b >= limit
        if (aIn) out.add(this[2 * i], this[2 * i + 1])
        if (aIn != bIn) {
            val t = (limit - a) / (b - a)
            out.add(mix(this[2 * i], this[2 * j], t), mix(this[2 * i + 1], this[2 * j + 1], t))
        }
    }
    return out.toOutline()
}

/** Schneidet mit einem konvexen Vieleck. */
internal fun Outline.clippedToConvex(window: Outline): Outline {
    val side = if (window.signedArea() > 0) 1 else -1
    var p = this
    val n = window.corners
    for (i in 0 until n) {
        if (p.isEmpty()) break
        val ax = window[2 * i]
        val ay = window[2 * i + 1]
        val bx = window[2 * ((i + 1) % n)]
        val by = window[2 * ((i + 1) % n) + 1]
        val out = PointList()
        val m = p.corners
        for (j in 0 until m) {
            val k = (j + 1) % m
            val a = side * ((bx - ax) * (p[2 * j + 1] - ay) - (by - ay) * (p[2 * j] - ax))
            val b = side * ((bx - ax) * (p[2 * k + 1] - ay) - (by - ay) * (p[2 * k] - ax))
            if (a >= 0) out.add(p[2 * j], p[2 * j + 1])
            if (a >= 0 != b >= 0) {
                val t = a / (a - b)
                out.add(mix(p[2 * j], p[2 * k], t), mix(p[2 * j + 1], p[2 * k + 1], t))
            }
        }
        p = out.toOutline()
    }
    return p
}

/** Konvexe Hülle. */
internal fun convexHull(points: Outline): Outline {
    val sorted = (0 until points.corners).sortedWith { a, b ->
        val byX = points[2 * a].compareTo(points[2 * b])
        if (byX != 0) byX else points[2 * a + 1].compareTo(points[2 * b + 1])
    }
    val out = PointList()
    fun half(order: List<Int>) {
        val chain = IntArray(order.size)
        var n = 0
        for (p in order) {
            while (n > 1 && turn(points, chain[n - 2], chain[n - 1], p) <= 1e-12) n--
            chain[n++] = p
        }
        for (i in 0 until n - 1) out.add(points[2 * chain[i]], points[2 * chain[i] + 1])
    }
    half(sorted)
    half(sorted.asReversed())
    return out.toOutline()
}

private fun turn(p: Outline, o: Int, a: Int, b: Int): Double =
    (p[2 * a] - p[2 * o]) * (p[2 * b + 1] - p[2 * o + 1]) - (p[2 * a + 1] - p[2 * o + 1]) * (p[2 * b] - p[2 * o])

/** Lässt Punkte weg, die weniger als [tolerance] neben der Linie ihrer Nachbarn liegen. */
internal fun Outline.simplified(tolerance: Double): Outline {
    val xs = ArrayList<Double>(corners)
    val ys = ArrayList<Double>(corners)
    for (i in 0 until corners) {
        xs += this[2 * i]
        ys += this[2 * i + 1]
    }
    var changed = true
    while (changed && xs.size > 3) {
        changed = false
        var i = 0
        while (i < xs.size && xs.size > 3) {
            val n = xs.size
            val a = (i + n - 1) % n
            val c = (i + 1) % n
            val l = distance(xs[c], ys[c], xs[a], ys[a])
            val d = if (l < 1e-9) 0.0 else abs((xs[c] - xs[a]) * (ys[a] - ys[i]) - (xs[a] - xs[i]) * (ys[c] - ys[a])) / l
            if (d < tolerance) {
                xs.removeAt(i)
                ys.removeAt(i)
                changed = true
                i++ // der Nachbar bleibt in dieser Runde stehen, sonst verschwinden ganze Bögen
            }
            i++
        }
    }
    return outline(xs.size) { xs[it] to ys[it] }
}

/** Schiebt einen konvexen Umriss um [width] nach außen. */
internal fun Outline.grown(width: Double): Outline {
    val n = corners
    val s = if (signedArea() > 0) 1 else -1
    return outline(n) { i ->
        val a = (i + n - 1) % n
        val b = (i + 1) % n
        val x = this[2 * i]
        val y = this[2 * i + 1]
        val ax = (y - this[2 * a + 1]) * s
        val ay = (this[2 * a] - x) * s
        val bx = (this[2 * b + 1] - y) * s
        val by = (x - this[2 * b]) * s
        val al = distance(ax, ay, 0.0, 0.0).orOne()
        val bl = distance(bx, by, 0.0, 0.0).orOne()
        val mx = ax / al + bx / bl
        val my = ay / al + by / bl
        val f = min(1 / ((mx * mx + my * my) / 2).orOne(), 1.6)
        x + mx * width * f to y + my * width * f
    }
}

internal fun Double.orOne(): Double = if (this == 0.0) 1.0 else this
