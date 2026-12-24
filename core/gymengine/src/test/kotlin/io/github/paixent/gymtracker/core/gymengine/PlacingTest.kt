package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.compare.Reference
import io.github.paixent.gymtracker.core.gymengine.floorplan.FloorPoint
import io.github.paixent.gymtracker.core.gymengine.floorplan.Floorplan
import io.github.paixent.gymtracker.core.gymengine.floorplan.PathCurve
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacingTest {
    private val room = GymLayout(floorLevel = 1)

    private fun layoutOf(vararg items: PlacedItem) = room.copy(items = items.toList())

    @Test
    fun placeOutsideTheRoomIsRejected() {
        assertEquals(PlaceCheck.OUTSIDE, checkPlace(room, Equipment.LAUFBAND, Cell(4, 0), 0))
        assertEquals(PlaceCheck.OUTSIDE, checkPlace(room, Equipment.MATTE, Cell(-1, 0), 0))
        assertEquals(PlaceCheck.OK, checkPlace(room, Equipment.LAUFBAND, Cell(3, 0), 0))
    }

    @Test
    fun occupiedPlaceIsRejectedExceptForTheItemItself() {
        val layout = layoutOf(PlacedItem(1, Equipment.LAUFBAND, cell = Cell(2, 2)))
        assertEquals(PlaceCheck.OCCUPIED, checkPlace(layout, Equipment.PFLANZE, Cell(3, 2), 0))
        assertEquals(PlaceCheck.OK, checkPlace(layout, Equipment.LAUFBAND, Cell(3, 2), 0, ignoreId = 1))
    }

    @Test
    fun doorStaysFree() {
        assertEquals(PlaceCheck.DOOR, checkPlace(room, Equipment.PFLANZE, Cell(0, 4), 0))
    }

    @Test
    fun wayToEveryItemStaysFree() {
        // eine Wand aus Regalen quer durch den Raum, dahinter steht der Wasserspender
        val layout = layoutOf(
            PlacedItem(1, Equipment.WASSERSPENDER, cell = Cell(5, 0)),
            PlacedItem(2, Equipment.HANTELREGAL, cell = Cell(0, 2)),
        )
        assertEquals(PlaceCheck.BLOCKED_WAY, checkPlace(layout, Equipment.HANTELREGAL, Cell(3, 2), 0))
        assertEquals(PlaceCheck.OK, checkPlace(layout, Equipment.HANTELREGAL, Cell(3, 2), 0, checksWays = false))
    }

    @Test
    fun placesAndWaysMatchTheSimulation() {
        val reference = Reference.load("floor")
        for ((title, rows) in reference.cases) {
            val words = rows[0].split(' ')
            val items = words.drop(1).mapIndexed { i, id -> PlacedItem(i + 1L, Equipment.byId(id)!!) }
            val layout = placeAll(GymLayout(items, floorLevel = words[0].toInt()))
            val plan = Floorplan(roomSize(layout.floorLevel), layout.items)
            assertEquals(title, rows[1], places(layout))
            for (check in rows[2].split(' ')) {
                val (id, x, y, r, own) = check.split(',')
                val result = checkPlace(layout, Equipment.byId(id)!!, Cell(x.toInt(), y.toInt()), r.toInt(), own.toLong().takeIf { it > 0 })
                assertEquals("$title $check", NAMES[check.substringAfterLast(',')], result)
            }
            plan.items.zip(rows[3].split(' ')).forEach { (item, expected) ->
                val a = plan.access(item)
                if (expected == "-") assertEquals(null, a) else assertClose("$title $item", expected, listOf(a!!.index.toDouble(), a.x, a.y))
            }
            for (spot in rows[4].split(' ')) {
                val v = spot.split(',')
                val p = plan.freeSpot(v[0].toDouble(), v[1].toDouble(), v[2].toDouble(), v[3].toInt())
                assertClose("$title $spot", v.drop(4).joinToString(","), listOfNotNull(p?.x, p?.y))
            }
            for (way in rows[5].split(' ')) checkWay(title, plan, way.split(','))
            assertEquals(title, rows[6], places(growRoom(layout, minOf(5, layout.floorLevel + 1))))
        }
    }

    private fun checkWay(title: String, plan: Floorplan, v: List<String>) {
        val from = FloorPoint(v[0].toDouble(), v[1].toDouble())
        val to = FloorPoint(v[2].toDouble(), v[3].toDouble())
        val route = plan.route(from, to, plan.items.firstOrNull { v[4] == "1" && it.id == 1L })
        if (v[5] == "-") return assertEquals("$title $v", null, route)
        val curve = PathCurve(route!!)
        val s = v[v.size - 4].toDouble()
        val points = route.flatMap { listOf(it.x, it.y) }
        assertClose("$title $v", v.drop(5).joinToString(","), points + listOf(curve.length, s, curve.x(s), curve.y(s), curve.yaw(s)))
    }

    private fun places(layout: GymLayout) = layout.items.joinToString(" ") { o -> o.cell?.let { "${it.x},${it.y},${o.rotation}" } ?: "-" }

    private fun assertClose(message: String, expected: String, actual: List<Double>) {
        val numbers = expected.split(',').mapNotNull { it.toDoubleOrNull() }
        assertEquals(message, numbers.size, actual.size)
        numbers.zip(actual).forEachIndexed { i, (e, a) -> assertTrue("$message: Wert $i ist $a", abs(e - a) < if (i == numbers.lastIndex) 0.5 else 0.003) }
    }

    /** Wer die Fläche vergrößert, verliert kein Gerät, und danach ist jeder Platz erlaubt. */
    @Test
    fun growingTheRoomKeepsEveryItemInAValidPlace() {
        val bought = listOf(
            Equipment.KURZHANTELN, Equipment.FLACHBANK, Equipment.LANGHANTEL, Equipment.MATTE, Equipment.HANTELREGAL, Equipment.BRUSTPRESSE,
            Equipment.POWER_RACK, Equipment.LATZUG, Equipment.BEINPRESSE, Equipment.MUSIKANLAGE, Equipment.LAUFBAND,
        )
        for (n in 0 until 60) {
            val items = bought.mapIndexed { i, item -> PlacedItem(i + 1L, item) }.filterIndexed { i, _ -> (i * 7 + n) % 5 != 0 }
            var layout = placeAll(GymLayout(items))
            for (level in 1..4) {
                val before = layout.items.count { it.cell != null }
                layout = growRoom(layout, level)
                assertEquals(level, layout.floorLevel)
                assertTrue("Raum $n, Stufe $level", layout.items.count { it.cell != null } >= before)
                for (o in layout.items) {
                    val cell = o.cell ?: continue
                    assertEquals("Raum $n, Stufe $level: $o", PlaceCheck.OK, checkPlace(layout, o.item, cell, o.rotation, o.id))
                }
            }
        }
    }

    @Test
    fun walkerFindsAWayFromTheDoorToEveryReachableItem() {
        val layout = placeAll(GymLayout(Equipment.entries.mapIndexed { i, item -> PlacedItem(i + 1L, item) }, floorLevel = 5))
        val plan = Floorplan(roomSize(5), layout.items)
        for (item in plan.items) {
            val access = plan.access(item) ?: continue
            assertTrue("$item", access.isReachable)
            assertNotNull("$item", plan.route(FloorPoint(plan.doorX, plan.doorY), FloorPoint(access.x, access.y), item))
        }
    }

    private companion object {
        val NAMES = mapOf(
            "ok" to PlaceCheck.OK, "aussen" to PlaceCheck.OUTSIDE, "belegt" to PlaceCheck.OCCUPIED, "tuer" to PlaceCheck.DOOR, "weg" to PlaceCheck.BLOCKED_WAY,
        )
    }
}
