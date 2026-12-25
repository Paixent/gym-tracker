package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.floorplan.Floorplan
import io.github.paixent.gymtracker.core.gymengine.room.Doorway
import kotlin.math.abs
import kotlin.math.min

/** Ob ein Gerät an einer Stelle stehen darf. */
enum class PlaceCheck {
    OK,

    /** Ragt über die Fläche hinaus. */
    OUTSIDE,

    /** Dort steht schon etwas. */
    OCCUPIED,

    /** Das Feld vor der Tür muss frei bleiben. */
    DOOR,

    /** Danach käme man an ein Gerät nicht mehr heran. */
    BLOCKED_WAY,
}

data class Place(val cell: Cell, val rotation: Int)

/**
 * Prüft einen Platz für [item]. [ignoreId] ist das Gerät selbst, wenn es nur umzieht.
 * Mit [checksWays] müssen auch alle Geräte erreichbar bleiben, die es vorher waren.
 */
fun checkPlace(
    layout: GymLayout, item: Equipment, cell: Cell, rotation: Int, ignoreId: Long? = null, checksWays: Boolean = true,
): PlaceCheck = PlaceSearch(layout, ignoreId).check(item, cell, rotation, checksWays)

/** Bester freier Platz für [item]. Tür und Wege bleiben frei, Großes kommt an die Wand. Null, wenn nichts passt. */
fun findPlace(layout: GymLayout, item: Equipment): Place? = PlaceSearch(layout, null).best(item)

/** Gibt jedem Gerät ohne Platz einen, Großes zuerst. Was nicht passt, bleibt ohne Platz. */
fun placeAll(layout: GymLayout): GymLayout {
    var result = layout
    for (o in layout.items.filter { it.cell == null }.sortedByDescending { it.item.width * it.item.depth }) result = result.withPlaceFor(o)
    return result
}

/**
 * Der nächste Platz, wenn das Gerät [id] gedreht wird: eine Vierteldrehung weiter, notfalls ein Feld verschoben oder noch weiter gedreht.
 * Null, wenn es an der Stelle gar nicht geht.
 */
fun rotatedPlace(layout: GymLayout, id: Long): Place? {
    val o = layout.items.find { it.id == id } ?: return null
    val cell = o.cell ?: return null
    val search = PlaceSearch(layout, id)
    for (quarters in 1..3) {
        val rotation = (o.rotation + quarters) % 4
        // um die Mitte drehen
        val x = cell.x + Math.floorDiv(o.item.widthAt(o.rotation) - o.item.widthAt(rotation) + 1, 2)
        val y = cell.y + Math.floorDiv(o.item.depthAt(o.rotation) - o.item.depthAt(rotation) + 1, 2)
        val cells = arrayListOf(Cell(x, y), cell)
        if (quarters != 2) cells += listOf(Cell(x - 1, y), Cell(x + 1, y), Cell(x, y - 1), Cell(x, y + 1))
        cells.firstOrNull { search.check(o.item, it, rotation, checksWays = true) == PlaceCheck.OK }?.let { return Place(it, rotation) }
    }
    return null
}

/**
 * Vergrößert die Fläche auf [floorLevel]. Die Tür wandert dabei mit, darum bekommen Geräte einen neuen Platz,
 * die jetzt vor ihr stehen oder einen Weg versperren. Was im Lager ist, bleibt dort.
 */
fun growRoom(layout: GymLayout, floorLevel: Int): GymLayout {
    var result = layout.copy(floorLevel = floorLevel)
    for (checksWays in listOf(false, true)) {
        for (id in layout.items.map { it.id }) {
            val o = result.items.first { it.id == id }
            val cell = o.cell ?: continue
            if (checkPlace(result, o.item, cell, o.rotation, o.id, checksWays) == PlaceCheck.OK) continue
            val moved = o.copy(cell = null)
            result = result.with(moved).withPlaceFor(moved)
        }
    }
    return result
}

private fun GymLayout.with(item: PlacedItem) = copy(items = items.map { if (it.id == item.id) item else it })

private fun GymLayout.withPlaceFor(item: PlacedItem): GymLayout {
    val place = findPlace(this, item.item) ?: return this
    return with(item.copy(cell = place.cell, rotation = place.rotation))
}

/** Prüft viele Plätze im selben Raum. Die Wege ohne das neue Gerät werden dabei nur einmal gesucht. */
internal class PlaceSearch(layout: GymLayout, ignoreId: Long?) {
    private val size = roomSize(layout.floorLevel)
    private val others = layout.items.filter { it.cell != null && it.id != ignoreId }
    private val door = Doorway(size).cell
    private val before by lazy(LazyThreadSafetyMode.NONE) { Floorplan(size, others) }

    fun check(item: Equipment, cell: Cell, rotation: Int, checksWays: Boolean): PlaceCheck {
        val width = item.widthAt(rotation)
        val depth = item.depthAt(rotation)
        if (cell.x < 0 || cell.y < 0 || cell.x + width > size.width || cell.y + depth > size.depth) return PlaceCheck.OUTSIDE
        fun overlaps(at: Cell, w: Int, d: Int) = cell.x < at.x + w && at.x < cell.x + width && cell.y < at.y + d && at.y < cell.y + depth
        if (others.any { overlaps(it.cell!!, it.item.widthAt(it.rotation), it.item.depthAt(it.rotation)) }) return PlaceCheck.OCCUPIED
        if (overlaps(door, 1, 1)) return PlaceCheck.DOOR
        return if (!checksWays || keepsWaysFree(PlacedItem(NEW, item, 1, cell, rotation))) PlaceCheck.OK else PlaceCheck.BLOCKED_WAY
    }

    private fun keepsWaysFree(item: PlacedItem): Boolean {
        val after = Floorplan(size, others + item)
        if (after.access(item)?.isReachable == false) return false
        return others.none { after.access(it)?.isReachable == false && before.canUse(it) }
    }

    fun best(item: Equipment): Place? {
        var best: Place? = null
        var lowest = 1e9
        for (rotation in listOf(0, 3, 1, 2)) {
            for (y in 0..size.depth - item.depthAt(rotation)) {
                for (x in 0..size.width - item.widthAt(rotation)) {
                    val score = score(item, x, y, rotation)
                    if (score < lowest && check(item, Cell(x, y), rotation, checksWays = true) == PlaceCheck.OK) {
                        lowest = score
                        best = Place(Cell(x, y), rotation)
                    }
                }
            }
        }
        return best
    }

    /** Je kleiner, desto besser: hinten an der Wand, die Vorderseite zum Betrachter. */
    private fun score(item: Equipment, x: Int, y: Int, rotation: Int): Double {
        val showsBack = rotation == 1 || rotation == 2
        if (item in IN_THE_ROOM) {
            return abs(x + item.widthAt(rotation) / 2.0 - size.width * 0.6) + abs(y + item.depthAt(rotation) / 2.0 - size.depth * 0.68) +
                (if (rotation != 0) 0.9 else 0.0) + (if (showsBack) 1.5 else 0.0)
        }
        val fromCorner = (x + y) * 0.12 + (if (rotation != 0) 0.7 else 0.0) + (if (showsBack) 2.5 else 0.0)
        return min(x, y) * (if (item in AT_THE_WALL) 3.0 else 0.8) + fromCorner
    }

    private companion object {
        const val NEW = -7L
        val AT_THE_WALL = setOf(
            Equipment.HANTELREGAL, Equipment.KABELZUG, Equipment.WASSERSPENDER, Equipment.KURZHANTELN, Equipment.KETTLEBELLS,
            Equipment.BRUSTPRESSE, Equipment.LATZUG, Equipment.PFLANZE, Equipment.MUSIKANLAGE,
        )
        val IN_THE_ROOM = setOf(Equipment.LAUFBAND, Equipment.SPINNING_RAD, Equipment.MATTE, Equipment.FLACHBANK, Equipment.LANGHANTEL)
    }
}
