package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.Cell
import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.geometry.Placement
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.solid.Group
import io.github.paixent.gymtracker.core.gymengine.solid.Mesh
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.Role
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import io.github.paixent.gymtracker.core.gymengine.solid.Tag
import io.github.paixent.gymtracker.core.gymengine.solid.toMesh
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Ein Gerät, einmal gebaut. Mehrere [Machine] und mehrere Threads dürfen sich dasselbe Modell teilen. */
internal class ItemModel(val item: Equipment, val level: Int, solids: List<Solid>) {
    class Piece(val mesh: Mesh, val group: Group, val role: Role, val tag: Tag?)

    val pieces: List<Piece> = solids.map { Piece(it.toMesh(), it.group, roleOf(it), it.tag) }

    private fun roleOf(s: Solid): Role = when (s.group) {
        Group.STACK, Group.LEFT_STACK, Group.RIGHT_STACK -> Role.STACK
        Group.STACK_GAP, Group.LEFT_GAP, Group.RIGHT_GAP -> Role.STACK_GAP
        Group.LEFT_HANDLE, Group.RIGHT_HANDLE -> Role.GRIP
        // Bei diesen beiden hängt die ganze Stange an den Händen, auch ihre Enden
        Group.BAR -> if (s.isGrip || item == Equipment.LATZUG || item == Equipment.RUDERGERAET) Role.GRIP else Role.NONE
        else -> if (s.isGrip) Role.GRIP else Role.NONE
    }
}

/** Ein aufgestelltes Gerät: feste Teile, bewegliche Gruppen und die Grundfläche im Raum. */
internal class Machine(val id: Long, val model: ItemModel, val cell: Cell, val rotation: Int, brightness: Double = 1.0) {
    val item = model.item
    val level = model.level
    val placement = Placement.of(cell.x.toDouble(), cell.y.toDouble(), item.width.toDouble(), item.depth.toDouble(), rotation)
    val width = item.widthAt(rotation)
    val depth = item.depthAt(rotation)

    val fixed = ArrayList<Part>()
    val moving = ArrayList<Part>()
    private val groups = arrayOfNulls<Array<Part>>(Group.entries.size)

    // eigene Achsen des Geräts im Raum
    private val axisX = placement.direction(1.0, 0.0, 0.0, Point3())
    private val axisY = placement.direction(0.0, 1.0, 0.0, Point3())
    private val axisZ = Point3(0.0, 0.0, 1.0)

    private val origin = Point3()
    private val a = Point3()
    private val b = Point3()
    private val c = Point3()

    init {
        placement.point(0.0, 0.0, 0.0, origin)
        val byGroup = Group.entries.map { ArrayList<Part>() }
        for (piece in model.pieces) {
            val part = Part(piece.mesh, piece.role, tag = piece.tag)
            part.brightness = brightness
            part.place(axisX, axisY, axisZ, origin)
            if (piece.group == Group.FIXED) {
                fixed += part
            } else {
                moving += part
                byGroup[piece.group.ordinal] += part
            }
        }
        for (g in Group.entries) if (byGroup[g.ordinal].isNotEmpty()) groups[g.ordinal] = byGroup[g.ordinal].toTypedArray()
        rest()
    }

    fun has(group: Group): Boolean = groups[group.ordinal] != null

    // Alle Funktionen hier unten laufen in der Bildschleife und legen nichts an.

    /** Verschiebt eine Gruppe um (x, y, z) in Gerätekoordinaten. */
    fun move(group: Group, x: Double, y: Double, z: Double) {
        val parts = groups[group.ordinal] ?: return
        placement.point(x, y, z, origin)
        for (p in parts) p.place(axisX, axisY, axisZ, origin)
    }

    /** Dreht eine Gruppe in der x-z-Ebene um den Punkt ([pivotX], [pivotZ]). */
    fun turn(group: Group, pivotX: Double, pivotZ: Double, angle: Double) {
        val parts = groups[group.ordinal] ?: return
        val cos = cos(angle)
        val sin = sin(angle)
        placement.direction(cos, 0.0, sin, a)
        placement.direction(-sin, 0.0, cos, b)
        placement.point(pivotX - (cos * pivotX - sin * pivotZ), 0.0, pivotZ - (sin * pivotX + cos * pivotZ), origin)
        for (p in parts) p.place(a, axisY, b, origin)
    }

    /** Spannt ein Seil von einem Punkt am Gerät zu einem Punkt im Raum. */
    fun stretchTo(group: Group, x: Double, y: Double, z: Double, end: Point3) {
        val parts = groups[group.ordinal] ?: return
        placement.point(x, y, z, a)
        for (p in parts) p.placeAlong(a, end, 1.0)
    }

    private fun stretch(group: Group, x: Double, y: Double, z: Double, endX: Double, endY: Double, endZ: Double) =
        stretchTo(group, x, y, z, placement.point(endX, endY, endZ, b))

    /** Legt die Stange mit ihrer Mitte nach [center] und entlang [direction], beides im Raum. */
    fun placeBar(center: Point3, direction: Point3) {
        val parts = groups[Group.BAR.ordinal] ?: return
        val along = a.set(direction).normalize()
        // waagrecht und quer zur Stange
        val across = b.set(-along.y, along.x, 0.0).normalize()
        val up = c.cross(along, across)
        val rest = barRest(item)
        if (item == Equipment.LANGHANTEL) {
            for (p in parts) p.place(along, across, up, barOrigin(center, along, across, up, rest))
        } else {
            across.scale(-1.0)
            for (p in parts) p.place(across, along, up, barOrigin(center, across, along, up, rest))
        }
    }

    private fun barOrigin(center: Point3, u: Point3, w: Point3, d: Point3, rest: Point3): Point3 = origin.set(
        center.x - u.x * rest.x - w.x * rest.y - d.x * rest.z,
        center.y - u.y * rest.x - w.y * rest.y - d.y * rest.z,
        center.z - u.z * rest.x - w.z * rest.y - d.z * rest.z,
    )

    /** Hebt den Gewichtsblock um [up] an. Das Stück Führungsstange ab [gapFrom] streckt sich in die Lücke darunter. */
    fun lift(stack: Group, gap: Group, up: Double, gapFrom: Double) {
        move(stack, 0.0, 0.0, up)
        val parts = groups[gap.ordinal] ?: return
        val stretch = max(0.02, up) / 0.02
        for (p in parts) {
            placement.point(0.0, 0.0, gapFrom - stretch * (p.mesh.centerZ - 0.01), origin)
            p.place(axisX, axisY, axisZ, origin, stretch)
        }
    }

    /** Alles in Ruhelage. */
    fun rest() {
        when (item) {
            Equipment.BRUSTPRESSE -> press(0.0)
            Equipment.LATZUG -> {
                val h = Pulldown.HANDLE
                move(Group.BAR, h.x, h.y, h.z)
                stretch(Group.CABLE, Pulldown.PULLEY.x, Pulldown.PULLEY.y, Pulldown.PULLEY.z, h.x, h.y, h.z + 0.12)
                lift(Group.STACK, Group.STACK_GAP, 0.0, STACK_GAP_FROM)
            }
            Equipment.BEINPRESSE -> slide(0.0)
            Equipment.LAUFBAND -> runBelt(0.0)
            Equipment.SPINNING_RAD -> pedal(0.1)
            Equipment.RUDERGERAET -> {
                val h = Rower.HANDLE
                move(Group.SEAT, 0.0, 0.0, 0.0)
                move(Group.BAR, h.x, h.y, h.z)
                stretch(Group.CABLE, Rower.CABLE.x, Rower.CABLE.y, Rower.CABLE.z, h.x - 0.1, h.y, h.z)
            }
            Equipment.KABELZUG -> for (tower in 0..1) placePulley(tower, 1.4, null, null, 0.0)
            else -> move(Group.BAR, 0.0, 0.0, 0.0)
        }
    }

    /** Brustpresse: 0 ist der Arm hinten, 1 ganz vorne. */
    fun press(amount: Double) {
        turn(Group.ARM, ChestPress.PIVOT_X, ChestPress.PIVOT_Z, radians((ChestPress.PRESSED_ANGLE - ChestPress.REST_ANGLE) * amount))
        lift(Group.STACK, Group.STACK_GAP, amount * 0.26, STACK_GAP_FROM)
    }

    /** Beinpresse: Weg des Schlittens entlang der Schiene. */
    fun slide(way: Double) = move(Group.SLED, cos(LegPress.ANGLE) * way, 0.0, sin(LegPress.ANGLE) * way)

    /** Laufband: [way] in Umläufen des Bands. */
    fun runBelt(way: Double) {
        val slats = groups[Group.BELT.ordinal] ?: return
        for (i in slats.indices) {
            val t = ((way + i / BELT_SLATS.toDouble()) % 1 + 1) % 1
            placement.point(0.8 + t * BELT_LENGTH, 0.0, 0.2325, origin)
            slats[i].place(axisX, axisY, axisZ, origin)
        }
    }

    /** Spinning-Rad: [turns] in Umdrehungen der Kurbel. */
    fun pedal(turns: Double) {
        val angle = -turns * 6.2832
        turn(Group.CRANK, Bike.CRANK_X, Bike.CRANK_Z, angle)
        turn(Group.WHEEL, Bike.WHEEL_X, Bike.WHEEL_Z, angle * 3.2)
        val x = Bike.CRANK_RADIUS * cos(angle)
        val z = Bike.CRANK_RADIUS * sin(angle)
        move(Group.PEDAL_LEFT, Bike.CRANK_X + x, 0.6, Bike.CRANK_Z + z)
        move(Group.PEDAL_RIGHT, Bike.CRANK_X - x, 0.4, Bike.CRANK_Z - z)
    }

    /**
     * Kabelzug: Rolle von Turm [tower] auf Höhe [height], das Seil zur Hand [hand] im Raum oder herabhängend.
     * [grip] ist die Richtung des Griffs in der Hand, null lässt ihn am Seil hängen. [pull] hebt den Gewichtsblock.
     */
    fun placePulley(tower: Int, height: Double, hand: Point3?, grip: Point3?, pull: Double) {
        val isLeft = tower == 0
        val x = CableStation.x(tower)
        val y = CableStation.Y + 0.1
        val cable = if (isLeft) Group.LEFT_CABLE else Group.RIGHT_CABLE
        val handle = if (isLeft) Group.LEFT_HANDLE else Group.RIGHT_HANDLE
        move(if (isLeft) Group.LEFT_PULLEY else Group.RIGHT_PULLEY, x, CableStation.Y + 0.06, height)
        if (hand != null) stretchTo(cable, x, y, height, hand) else stretch(cable, x, y, height, x, y + 0.02, height - 0.16)
        if (hand != null && grip != null) placeHandle(handle, hand, grip) else move(handle, x, y + 0.02, height - 0.17)
        lift(
            if (isLeft) Group.LEFT_STACK else Group.RIGHT_STACK,
            if (isLeft) Group.LEFT_GAP else Group.RIGHT_GAP,
            pull * 0.5,
            CABLE_GAP_FROM,
        )
    }

    private fun placeHandle(handle: Group, hand: Point3, grip: Point3) {
        val parts = groups[handle.ordinal] ?: return
        val l = sqrt(grip.x * grip.x + grip.y * grip.y).let { if (it == 0.0) 1e-6 else it }
        val across = if (abs(grip.z) > 0.95) a.set(0.0, 1.0, 0.0) else a.set(-grip.y / l, grip.x / l, 0.0)
        val up = b.cross(grip, across)
        for (p in parts) p.place(grip, across, up, hand)
    }

    companion object {
        /** Ein Umlauf des sichtbaren Bands in Feldern. */
        const val BELT_LENGTH = 1.98
        const val STACK_GAP_FROM = 0.585
        private const val CABLE_GAP_FROM = 0.555

        private val NO_REST = Point3()
        private val RACK_BAR = Point3().set(Rack.BAR)
        private val BENCH_BAR = Point3().set(Bench.BAR)
        private val FLOOR_BAR = Point3().set(FloorBar.CENTER)

        /** Mitte der Stange in Ruhe, in Gerätekoordinaten. */
        fun barRest(item: Equipment): Point3 = when (item) {
            Equipment.POWER_RACK -> RACK_BAR
            Equipment.FLACHBANK -> BENCH_BAR
            Equipment.LANGHANTEL -> FLOOR_BAR
            else -> NO_REST
        }
    }
}

