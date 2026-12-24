package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.compare.Recorder
import io.github.paixent.gymtracker.core.gymengine.compare.Reference
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.render.RUN_DOWN_MATERIALS
import io.github.paixent.gymtracker.core.gymengine.render.materialsOf
import io.github.paixent.gymtracker.core.gymengine.room.RoomBuilder
import io.github.paixent.gymtracker.core.gymengine.room.doorLeaf
import org.junit.Test

/** Leere Räume sehen aus wie in der Simulation: jede Fläche in Lage, Farbe und Reihenfolge. */
class RoomPictureTest {
    private val reference = Reference.load("room")

    private fun record(drawing: Drawing) = Recorder().also { drawing.paint(it, Contours(), 1f, 0f, 0f) }

    @Test
    fun allRoomsMatchTheSimulation() {
        for (title in reference.cases.keys.filter { it.endsWith(" base") }.map { it.removeSuffix(" base") }) checkRoom(title)
        for (style in RoomStyle.entries) {
            for (isOld in listOf(false, true)) {
                val out = Drawing()
                val materials = materialsOf(style, DEFAULT_ACCENT) + RUN_DOWN_MATERIALS
                FlatPainter(materials).solids(out, doorLeaf(style == RoomStyle.KELLER, isOld))
                reference.check("door ${style.name.lowercase()} $isOld", record(out))
            }
        }
        reference.finish("Räume")
    }

    private fun checkRoom(title: String) {
        val (style, size, wall, floor, open) = title.split(' ')
        val jobs = if (open == "-") emptySet() else open.split('+').map { Job.byId(it)!! }.toSet()
        val room = RoomBuilder(
            roomSize(size.toInt()), RoomStyle.valueOf(style.uppercase()), DEFAULT_ACCENT, WallKind.byId(wall), FloorKind.byId(floor), jobs,
        ).build()
        reference.check("$title base", record(room.base))
        val late = record(room.late)
        reference.check("$title late", late)
        reference.check("$title glows", Recorder().also { it.ops += late.ops.filter { o -> o.kind in "gce" } })
        reference.check("$title lamp", record(room.lampDrawing))
        room.bulbGlow?.let { reference.check("$title bulb", record(it)) }
        room.clutter.forEachIndexed { i, piece ->
            reference.check("$title piece$i", record(piece.drawing))
            reference.checkValues("$title box$i", listOf(piece.job.id, piece.x0, piece.y0, piece.x1, piece.y1, piece.dripY ?: "-"))
        }
        reference.checkValues("$title opening", room.opening.toList())
    }
}
