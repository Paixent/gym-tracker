package io.github.paixent.gymtracker.core.gymengine.floorplan

import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.geometry.browserLength
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class FloorPoint(@JvmField val x: Double, @JvmField val y: Double) {
    fun distanceTo(o: FloorPoint): Double = distance(x, y, o.x, o.y)
}

/** Sucht mit A* auf einem Raster von Viertelfeldern einen Weg um die Geräte und zieht ihn danach gerade. */
internal class RouteFinder(private val blocks: List<Block>, private val size: RoomSize) {
    private val columns = (size.width / Floorplan.GRID).roundToInt() + 1
    private val rows = (size.depth / Floorplan.GRID).roundToInt() + 1
    private val isFree = BooleanArray(columns * rows) { !isBlocked(it / rows * Floorplan.GRID, it % rows * Floorplan.GRID, Floorplan.CLEARANCE) }

    private fun isBlocked(x: Double, y: Double, clearance: Double): Boolean {
        val margin = Floorplan.MARGIN
        if (x < margin || y < margin || x > size.width - margin || y > size.depth - margin) return true
        for (b in blocks) if (x > b.x0 - clearance && x < b.x1 + clearance && y > b.y0 - clearance && y < b.y1 + clearance) return true
        return false
    }

    private fun point(node: Int) = FloorPoint(node / rows * Floorplan.GRID, node % rows * Floorplan.GRID)

    private fun nearestNode(p: FloorPoint): Int {
        var nearest = -1
        var shortest = 1e9
        for (k in isFree.indices) {
            if (!isFree[k]) continue
            val d = browserLength(k / rows * Floorplan.GRID - p.x, k % rows * Floorplan.GRID - p.y)
            if (d < shortest) {
                shortest = d
                nearest = k
            }
        }
        return nearest
    }

    fun find(from: FloorPoint, to: FloorPoint): List<FloorPoint>? {
        val start = nearestNode(from)
        val end = nearestNode(to)
        if (start < 0 || end < 0) return null
        val nodes = search(start, end) ?: return null
        return shorten(from, straighten(nodes.map(::point)), to)
    }

    private fun search(start: Int, end: Int): List<Int>? {
        val goal = point(end)
        val cost = DoubleArray(isFree.size) { 1e9 }
        val previous = IntArray(isFree.size) { -1 }
        val isDone = BooleanArray(isFree.size)
        val open = NodeHeap(isFree.size)
        fun rest(k: Int) = browserLength(k / rows * Floorplan.GRID - goal.x, k % rows * Floorplan.GRID - goal.y)
        cost[start] = 0.0
        open.push(start, rest(start))
        while (!open.isEmpty) {
            val c = open.pop()
            if (c == end) break
            if (isDone[c]) continue
            isDone[c] = true
            val column = c / rows
            val row = c % rows
            for (a in -1..1) {
                for (b in -1..1) {
                    val i = column + a
                    val j = row + b
                    if ((a == 0 && b == 0) || i < 0 || j < 0 || i >= columns || j >= rows) continue
                    val k = i * rows + j
                    if (!isFree[k] || isDone[k]) continue
                    // schräg nur, wenn beide Nachbarn frei sind, sonst ginge es über eine Ecke
                    val isDiagonal = a != 0 && b != 0
                    if (isDiagonal && (!isFree[column * rows + j] || !isFree[i * rows + row])) continue
                    val next = cost[c] + (if (isDiagonal) DIAGONAL else 1.0) * Floorplan.GRID
                    if (next < cost[k] - 1e-9) {
                        cost[k] = next
                        previous[k] = c
                        open.push(k, next + rest(k))
                    }
                }
            }
        }
        if (start != end && previous[end] < 0) return null
        return generateSequence(end) { previous[it].takeIf { p -> p >= 0 } }.toList().asReversed()
    }

    private fun canSee(a: FloorPoint, b: FloorPoint): Boolean {
        val n = ceil(a.distanceTo(b) / 0.06).toInt()
        return (1 until n).none { isBlocked(a.x + (b.x - a.x) * it / n, a.y + (b.y - a.y) * it / n, Floorplan.CLEARANCE - 0.02) }
    }

    /** Lässt alle Zwischenpunkte weg, die man auch direkt sieht. */
    private fun straighten(points: List<FloorPoint>): List<FloorPoint> {
        val out = arrayListOf(points[0])
        var i = 0
        while (i < points.lastIndex) {
            var j = points.lastIndex
            while (j > i + 1 && !canSee(points[i], points[j])) j--
            out += points[j]
            i = j
        }
        return out
    }

    /** Hängt Anfang und Ende an und nimmt Rasterpunkte weg, die nur einen kleinen Knick machen. */
    private fun shorten(from: FloorPoint, grid: List<FloorPoint>, to: FloorPoint): List<FloorPoint> {
        val all = listOf(from) + grid + to
        val points = all.filterIndexedTo(ArrayList()) { i, p -> i == 0 || p.distanceTo(all[i - 1]) > 0.12 }
        if (points.last() !== to) points[points.lastIndex] = to
        if (points.size > 2 && points[1].distanceTo(from) < 0.3 && canSee(points[2], from)) points.removeAt(1)
        if (points.size > 2) {
            val last = points.lastIndex
            if (points[last - 1].distanceTo(to) < 0.3 && canSee(points[last - 2], to)) points.removeAt(last - 1)
        }
        return points
    }

    private companion object {
        const val DIAGONAL = 1.4142135623730951
    }
}

/** Vorrangschlange über Rasterpunkte. Ein Punkt darf mehrmals darin liegen, es zählt sein letzter Rang. */
private class NodeHeap(nodes: Int) {
    private val rank = DoubleArray(nodes)
    private var heap = IntArray(256)
    private var size = 0
    val isEmpty: Boolean get() = size == 0

    fun push(node: Int, rank: Double) {
        this.rank[node] = rank
        if (size == heap.size) heap = heap.copyOf(size * 2)
        var i = size++
        while (i > 0) {
            val parent = (i - 1) shr 1
            if (this.rank[heap[parent]] <= rank) break
            heap[i] = heap[parent]
            i = parent
        }
        heap[i] = node
    }

    fun pop(): Int {
        val top = heap[0]
        val node = heap[--size]
        var i = 0
        while (true) {
            var c = 2 * i + 1
            if (c >= size) break
            if (c + 1 < size && rank[heap[c + 1]] < rank[heap[c]]) c++
            if (rank[heap[c]] >= rank[node]) break
            heap[i] = heap[c]
            i = c
        }
        heap[i] = node
        return top
    }
}

/** Linienzug mit runden Ecken, abgefragt nach der gelaufenen Strecke. */
internal class PathCurve(points: List<FloorPoint>) {
    private val xs: DoubleArray
    private val ys: DoubleArray
    private val way: DoubleArray

    init {
        val out = arrayListOf(points.first())
        for (i in 1 until points.lastIndex) roundCorner(points[i - 1], points[i], points[i + 1], out)
        if (points.size > 1) out += points.last()
        xs = DoubleArray(out.size) { out[it].x }
        ys = DoubleArray(out.size) { out[it].y }
        way = DoubleArray(out.size)
        for (i in 1 until out.size) way[i] = way[i - 1] + distance(xs[i], ys[i], xs[i - 1], ys[i - 1])
    }

    val length: Double get() = way[way.lastIndex]

    private fun roundCorner(a: FloorPoint, b: FloorPoint, c: FloorPoint, out: ArrayList<FloorPoint>) {
        val before = a.distanceTo(b)
        val after = c.distanceTo(b)
        val r = min(CORNER, min(before * 0.5, after * 0.5))
        val fromX = b.x + (a.x - b.x) / before * r
        val fromY = b.y + (a.y - b.y) / before * r
        val toX = b.x + (c.x - b.x) / after * r
        val toY = b.y + (c.y - b.y) / after * r
        for (k in 0..12) {
            val t = k / 12.0
            val u = 1 - t
            out += FloorPoint(u * u * fromX + 2 * u * t * b.x + t * t * toX, u * u * fromY + 2 * u * t * b.y + t * t * toY)
        }
    }

    fun x(s: Double): Double = at(xs, s)
    fun y(s: Double): Double = at(ys, s)

    private fun at(values: DoubleArray, distance: Double): Double {
        val s = max(0.0, min(length, distance))
        var a = 0
        var b = way.lastIndex
        while (b - a > 1) {
            val m = (a + b) shr 1
            if (way[m] <= s) a = m else b = m
        }
        val step = way[b] - way[a]
        val t = if (step > 1e-9) (s - way[a]) / step else 0.0
        return values[a] + (values[b] - values[a]) * t
    }

    /** Laufrichtung in Grad. */
    fun yaw(s: Double): Double {
        val a = max(0.0, s - AHEAD)
        val b = min(length, s + AHEAD)
        return atan2(y(b) - y(a), x(b) - x(a)) * 180 / Math.PI
    }

    private companion object {
        const val CORNER = 0.55
        const val AHEAD = 0.2
    }
}
