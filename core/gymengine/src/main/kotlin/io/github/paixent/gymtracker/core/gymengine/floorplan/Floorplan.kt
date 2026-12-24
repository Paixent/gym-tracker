package io.github.paixent.gymtracker.core.gymengine.floorplan

import io.github.paixent.gymtracker.core.gymengine.PlacedItem
import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.geometry.Placement
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import io.github.paixent.gymtracker.core.gymengine.room.Doorway
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Wie man zu einem Gerät kommt: über Zugang [index] an der Stelle ([x], [y]). */
internal class Access(val isReachable: Boolean, val index: Int, val x: Double, val y: Double)

internal fun PlacedItem.placement(): Placement {
    val at = checkNotNull(cell)
    return Placement.of(at.x.toDouble(), at.y.toDouble(), item.width.toDouble(), item.depth.toDouble(), rotation)
}

/** Was wo steht und wie man daran vorbeikommt. Ändert sich nicht, für neue Möbel gibt es einen neuen Grundriss. */
internal class Floorplan(val size: RoomSize, all: List<PlacedItem>) {
    val items: List<PlacedItem> = all.filter { it.cell != null }
    val door = Doorway(size)

    /** Hier steht, wer gerade durch die Tür gekommen ist. */
    val doorX = 0.55
    val doorY = door.middleY

    private val blocks: List<Block> = blocksWithout(null)
    private val accesses = HashMap<Long, Access?>()

    // Raster mit Viertelfeldern: von der Tür aus erreichbar
    private val columns = (size.width / GRID).roundToInt() + 1
    private val rows = (size.depth / GRID).roundToInt() + 1
    private val reached: BooleanArray by lazy(LazyThreadSafetyMode.NONE, ::floodFromDoor)

    private fun blocksWithout(ignored: PlacedItem?): List<Block> {
        val a = Point3()
        val b = Point3()
        val out = ArrayList<Block>()
        for (item in items) {
            if (item.id == ignored?.id) continue
            val placement = item.placement()
            for (k in item.item.blocks) {
                placement.point(k.x0, k.y0, 0.0, a)
                placement.point(k.x1, k.y1, 0.0, b)
                out += Block(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
            }
        }
        return out
    }

    /** Weg zwischen zwei Punkten, null wenn es keinen gibt. Über [walkable] darf gelaufen werden, etwa über die eigene Matte. */
    fun route(from: FloorPoint, to: FloorPoint, walkable: PlacedItem? = null): List<FloorPoint>? =
        RouteFinder(if (walkable == null) blocks else blocksWithout(walkable), size).find(from, to)

    /** Erster erreichbarer Zugang zu [item], null wenn dort niemand hinmuss. */
    fun access(item: PlacedItem): Access? = accesses.getOrPut(item.id) { findAccess(item) }

    private fun findAccess(item: PlacedItem): Access? {
        val spots = item.item.spots
        if (spots.isEmpty()) return null
        val placement = item.placement()
        val p = Point3()
        spots.forEachIndexed { i, spot ->
            placement.point(spot.x, spot.y, 0.0, p)
            val isInside = !(p.x < 0.24 || p.y < 0.24 || p.x > size.width - 0.24 || p.y > size.depth - 0.24)
            if (isInside && isReachable(p.x, p.y)) return Access(true, i, p.x, p.y)
        }
        placement.point(spots[0].x, spots[0].y, 0.0, p)
        return Access(false, -1, p.x, p.y)
    }

    fun canUse(item: PlacedItem): Boolean = access(item)?.isReachable == true

    private fun floodFromDoor(): BooleanArray {
        val closed = BooleanArray(columns * rows)
        for (i in 0 until columns) {
            for (j in 0 until rows) {
                val x = i * GRID
                val y = j * GRID
                closed[i * rows + j] = x < MARGIN || y < MARGIN || x > size.width - MARGIN || y > size.depth - MARGIN ||
                    blocks.any { x > it.x0 - CLEARANCE && x < it.x1 + CLEARANCE && y > it.y0 - CLEARANCE && y < it.y1 + CLEARANCE }
            }
        }
        val isReached = BooleanArray(columns * rows)
        val open = IntArray(columns * rows)
        var count = 0
        fun visit(i: Int, j: Int) {
            if (i < 0 || j < 0 || i >= columns || j >= rows) return
            val k = i * rows + j
            if (closed[k] || isReached[k]) return
            isReached[k] = true
            open[count++] = k
        }
        for (i in 0 until 6) {
            for (j in -2..2) visit(browserRound(doorX / GRID + i / 2.0 - 0.5), browserRound(doorY / GRID + j / 2.0))
        }
        while (count > 0) {
            val k = open[--count]
            val i = k / rows
            val j = k % rows
            visit(i + 1, j)
            visit(i - 1, j)
            visit(i, j + 1)
            visit(i, j - 1)
        }
        return isReached
    }

    /** Kommt man von der Tür aus dorthin? */
    fun isReachable(x: Double, y: Double): Boolean {
        val column = browserRound(x / GRID)
        val row = browserRound(y / GRID)
        for (d in 0..2) {
            for (i in max(0, column - d)..min(columns - 1, column + d)) {
                for (j in max(0, row - d)..min(rows - 1, row + d)) {
                    if (reached[i * rows + j] && !isBlockedBetween(i * GRID, j * GRID, x, y)) return true
                }
            }
        }
        return false
    }

    private fun isBlockedBetween(fromX: Double, fromY: Double, toX: Double, toY: Double): Boolean {
        val n = ceil(distance(toX, toY, fromX, fromY) / 0.08).toInt()
        for (i in 1 until n) {
            val x = fromX + (toX - fromX) * i / n
            val y = fromY + (toY - fromY) * i / n
            if (x < 0.1 || y < 0.1 || x > size.width - 0.1 || y > size.depth - 0.1) return true
            for (b in blocks) if (x > b.x0 - 0.06 && x < b.x1 + 0.06 && y > b.y0 - 0.06 && y < b.y1 + 0.06) return true
        }
        return false
    }

    /** Abstand zum nächsten Gerät, höchstens [longest]. */
    fun clearance(x: Double, y: Double, longest: Double): Double {
        var nearest = longest
        for (b in blocks) nearest = min(nearest, gap(b, x, y))
        return nearest
    }

    private fun gap(b: Block, x: Double, y: Double) = distance(max(max(b.x0 - x, 0.0), x - b.x1), max(max(b.y0 - y, 0.0), y - b.y1), 0.0, 0.0)

    /** Freie Stelle mit [room] Feldern Platz ringsum, möglichst nah an ([nearX], [nearY]) und am Licht. [variant] streut die Auswahl. */
    fun freeSpot(nearX: Double, nearY: Double, room: Double = 0.72, variant: Int = 0): FloorPoint? {
        val width = size.width
        val depth = size.depth
        val spots = ArrayList<ScoredSpot>()
        var x = 0.75
        while (x <= width - 0.7) {
            var y = 0.75
            while (y <= depth - 0.7) {
                var gap = min(min(x, y), min(width - x, depth - y)) + 0.1
                for (b in blocks) gap = min(gap, gap(b, x, y))
                if (distance(x, y, 0.5, door.middleY) < 0.8) gap -= 0.4
                val score = max(0.0, room - gap) * 9 + distance(x, y, nearX, nearY) * 0.55 +
                    distance(x, y, width * 0.56, depth * 0.5) * 0.3 + (x * 7.3 + y * 3.1 + variant) % 1 * 0.5
                spots += ScoredSpot(score, x, y, gap)
                y += GRID
            }
            x += GRID
        }
        spots.sortBy { it.score }
        return spots.take(24).firstOrNull { it.gap > 0.3 && isReachable(it.x, it.y) }?.let { FloorPoint(it.x, it.y) }
    }

    private class ScoredSpot(val score: Double, val x: Double, val y: Double, val gap: Double)

    internal companion object {
        /** Feines Raster für Laufwege. */
        const val GRID = 0.25

        /** So viel Abstand hält das Männchen zu Geräten und zur Wand. */
        const val CLEARANCE = 0.27
        const val MARGIN = 0.28

        private fun browserRound(v: Double): Int = Math.floor(v + 0.5).toInt()
    }
}
