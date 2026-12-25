package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.PlacedItem
import io.github.paixent.gymtracker.core.gymengine.equipment.ItemModel
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.geometry.COS30
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.solid.Part

/** Ein aufgestelltes Gerät mit allem, was sich dafür vorab ausrechnen lässt. Entsteht im Hintergrund. */
internal class Exhibit(val placed: PlacedItem, val model: ItemModel, brightness: Double) {
    val id = placed.id
    private val cell = checkNotNull(placed.cell)

    /** Bewegt sich mit dem Männchen und gehört dem Thread, der zeichnet. */
    val machine = Machine(id, model, cell, placed.rotation, brightness)

    /** Steht immer still und gehört dem Hintergrund, zum Backen der Bilder. */
    val twin = Machine(id, model, cell, placed.rotation, brightness)

    val footprint = Footprint(cell.x.toDouble(), cell.y.toDouble(), machine.width.toDouble(), machine.depth.toDouble())
    val area = areaOf(twin)
    val speaker = if (machine.item == Equipment.MUSIKANLAGE) Speaker(twin) else null

    /** Für jedes feste Teil die Nummern der festen Teile, die es verdecken. */
    private lateinit var coveredBy: Array<IntArray>

    // Ab hier gehört alles dem Thread, der zeichnet.

    /** Das Männchen hat Teile bewegt, sie müssen noch zurück in die Ruhelage. */
    @JvmField var isMoved = false

    private var updatedScale = 0.0
    private var updatedX = 0.0
    private var updatedY = 0.0
    private val isIncluded = BooleanArray(machine.fixed.size)
    private val pending = IntArray(machine.fixed.size)

    fun findCovers(renderer: PartRenderer) {
        val parts = twin.fixed
        for (p in parts) renderer.update(p)
        val covers = List(parts.size) { ArrayList<Int>() }
        for (i in parts.indices) {
            for (j in i + 1 until parts.size) {
                val f = renderer.order.compareTouching(parts[i], parts[j])
                if (f > 0) covers[j] += i else if (f < 0) covers[i] += j
            }
        }
        coveredBy = Array(parts.size) { covers[it].toIntArray() }
    }

    fun rest() {
        if (!isMoved) return
        isMoved = false
        machine.rest()
    }

    /** Bringt die festen Teile auf den Stand des Ausschnitts, falls der sich geändert hat. */
    fun updateFixed(renderer: PartRenderer, view: Projection) {
        if (view.scale == updatedScale && view.originX == updatedX && view.originY == updatedY) return
        updatedScale = view.scale
        updatedX = view.originX
        updatedY = view.originY
        val parts = machine.fixed
        for (i in parts.indices) renderer.update(parts[i])
    }

    /**
     * Hängt an [live] die festen Teile an, die etwas Beweglichem darin verdecken, und alles, was wiederum davor liegt.
     * Sie werden über das fertige Bild noch einmal gemalt, einsortiert zwischen die beweglichen.
     */
    fun addCovering(live: ArrayList<Part>, renderer: PartRenderer, taken: TakenParts) {
        val parts = machine.fixed
        val movingCount = live.size
        isIncluded.fill(false)
        var open = 0
        for (i in parts.indices) {
            val p = parts[i]
            if (taken.isTaken(this, p)) continue
            for (j in 0 until movingCount) {
                if (renderer.order.compareTouching(p, live[j]) > 0) {
                    isIncluded[i] = true
                    pending[open++] = i
                    break
                }
            }
        }
        while (open > 0) {
            val covers = coveredBy[pending[--open]]
            for (i in covers) {
                if (isIncluded[i]) continue
                isIncluded[i] = true
                pending[open++] = i
            }
        }
        for (i in parts.indices) if (isIncluded[i] && !taken.isTaken(this, parts[i])) live += parts[i]
    }

    private fun areaOf(machine: Machine): ScreenArea {
        val area = ScreenArea()
        area.clear()
        val p = Point3()
        for (list in listOf(machine.fixed, machine.moving)) {
            for (part in list) {
                val points = part.mesh.points
                for (i in points.indices step 3) {
                    part.transform(points[i].toDouble(), points[i + 1].toDouble(), points[i + 2].toDouble(), p)
                    area.include((p.x - p.y) * COS30, (p.x + p.y) / 2 - p.z)
                }
            }
        }
        area.include(area.left - MARGIN, area.top - MARGIN, area.right + MARGIN, area.bottom + MARGIN)
        return area
    }

    private companion object {
        const val MARGIN = 0.05
    }
}

/** Geräte von hinten nach vorne. */
internal fun List<Exhibit>.inPaintOrder(): List<Exhibit> {
    val waitsFor = IntArray(size)
    val before = List(size) { ArrayList<Int>() }
    for (i in indices) {
        for (j in i + 1 until size) {
            val c = this[i].footprint.comparedTo(this[j].footprint)
            if (c > 0) {
                before[j] += i
                waitsFor[i]++
            } else if (c < 0) {
                before[i] += j
                waitsFor[j]++
            }
        }
    }
    val left = indices.toMutableList()
    return List(size) {
        val next = left.filter { waitsFor[it] == 0 }.minByOrNull { this[it].footprint.x + this[it].footprint.y } ?: left.first()
        left -= next
        for (k in before[next]) waitsFor[k]--
        this[next]
    }
}
