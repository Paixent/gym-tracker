package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.Cell
import io.github.paixent.gymtracker.core.gymengine.GymLayout
import io.github.paixent.gymtracker.core.gymengine.PlaceCheck
import io.github.paixent.gymtracker.core.gymengine.PlaceSearch
import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.room.Doorway
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Ein Gerät am Finger. */
internal class Drag(val exhibit: Exhibit, layout: GymLayout, private val room: RoomSize, private val offsetX: Double, private val offsetY: Double) {
    val placed = exhibit.placed
    val home: Cell = checkNotNull(placed.cell)
    val width = placed.item.widthAt(placed.rotation)
    val depth = placed.item.depthAt(placed.rotation)
    private val search = PlaceSearch(layout, placed.id)

    /** Wo das Gerät schwebt, und das Feld darunter. */
    var x = home.x.toDouble()
        private set
    var y = home.y.toDouble()
        private set
    var cell = home
        private set
    var check = PlaceCheck.OK
        private set

    /** Erst wenn der Finger sich bewegt hat, hebt das Gerät ab. */
    var isLifted = false

    /** Steht schon auf dem neuen Platz, nur die Bilder dazu sind noch nicht fertig. */
    var isSettling = false
        private set

    fun moveTo(floorX: Double, floorY: Double) {
        x = (floorX - offsetX).coerceIn(-OVERHANG, room.width - width + OVERHANG)
        y = (floorY - offsetY).coerceIn(-OVERHANG, room.depth - depth + OVERHANG)
        val to = Cell(nearest(x, room.width - width), nearest(y, room.depth - depth))
        if (to == cell) return
        cell = to
        check = if (to == home) PlaceCheck.OK else search.check(placed.item, to, placed.rotation, checksWays = true)
    }

    private fun nearest(v: Double, last: Int) = floor(v + 0.5).toInt().coerceIn(0, last)

    fun settle() {
        isSettling = true
        x = cell.x.toDouble()
        y = cell.y.toDouble()
    }

    private companion object {
        const val OVERHANG = 0.35
    }
}

/** Raster, Tür und Markierungen am Boden beim Umbauen. */
internal class FloorMarks {
    private val path = Contours()

    fun paintGrid(pen: Pen, view: Projection, size: RoomSize, door: Doorway, style: RoomStyle, density: Double) {
        val color = if (style == RoomStyle.KELLER) 0xDCDCCB else 0xFFFFFF
        path.clear()
        for (i in 0..size.width) line(view, i.toDouble(), 0.0, i.toDouble(), size.depth.toDouble())
        for (i in 0..size.depth) line(view, 0.0, i.toDouble(), size.width.toDouble(), i.toDouble())
        pen.stroke(path, color, density.toFloat(), if (style == RoomStyle.KELLER) 0.2f else 0.42f)
        val x = door.cell.x.toDouble()
        val y = door.cell.y.toDouble()
        area(view, x + 0.06, y + 0.06, x + 0.94, y + 0.94)
        pen.fill(path, color, 0.16f)
        path.clear()
        for (i in 0 until 4) addArea(view, x + 0.14 + i * 0.2, y + 0.14, x + 0.21 + i * 0.2, y + 0.86)
        pen.fill(path, color, 0.3f)
    }

    /** Das ausgewählte Gerät. [isRefused] leuchtet kurz rot, wenn es dort nicht hin darf. */
    fun paintSelection(pen: Pen, view: Projection, at: Footprint, palette: Palette, isRefused: Boolean, density: Double) {
        area(view, at.x + 0.03, at.y + 0.03, at.x + at.width - 0.03, at.y + at.depth - 0.03)
        val accent = accentOf(palette)
        pen.fill(path, if (isRefused) BAD else accent, 0.34f)
        pen.stroke(path, if (isRefused) BAD_LINE else accent, (2.2 * density).toFloat(), closed = true)
    }

    fun paintDrag(pen: Pen, view: Projection, d: Drag, palette: Palette, density: Double) {
        val isOk = d.check == PlaceCheck.OK
        val x = d.cell.x.toDouble()
        val y = d.cell.y.toDouble()
        val width = d.width.toDouble()
        val depth = d.depth.toDouble()
        area(view, d.home.x + 0.05, d.home.y + 0.05, d.home.x + width - 0.05, d.home.y + depth - 0.05)
        pen.stroke(path, 0xDCDCCB, (1.2 * density).toFloat(), 0.35f, closed = true)
        val accent = accentOf(palette)
        area(view, x + 0.03, y + 0.03, x + width - 0.03, y + depth - 0.03)
        pen.fill(path, if (isOk) accent else BAD, 0.42f)
        pen.stroke(path, if (isOk) accent else BAD_LINE, (2.4 * density).toFloat(), closed = true)
        if (isOk) return
        path.clear()
        for (i in 0 until d.width + d.depth) {
            val from = max(0.0, i - depth + 0.5)
            val to = min(width, i + 0.5)
            if (to - from > 0.1) line(view, x + from, y + i + 0.5 - from, x + to, y + i + 0.5 - to)
        }
        pen.stroke(path, BAD_LINE, (3 * density).toFloat(), 0.55f)
    }

    private fun accentOf(palette: Palette) = palette.color(Material.ACCENT, 0, Palette.row(1.0))

    private fun area(view: Projection, x0: Double, y0: Double, x1: Double, y1: Double) {
        path.clear()
        addArea(view, x0, y0, x1, y1)
    }

    private fun addArea(view: Projection, x0: Double, y0: Double, x1: Double, y1: Double) {
        point(view, x0, y0)
        point(view, x1, y0)
        point(view, x1, y1)
        point(view, x0, y1)
        path.endContour()
    }

    private fun line(view: Projection, x0: Double, y0: Double, x1: Double, y1: Double) {
        point(view, x0, y0)
        point(view, x1, y1)
        path.endContour()
    }

    private fun point(view: Projection, x: Double, y: Double) = path.point(view.x(x, y).toFloat(), view.y(x, y, 0.0).toFloat())

    private companion object {
        const val BAD = 0xA8422F
        const val BAD_LINE = 0xC75A44
    }
}
