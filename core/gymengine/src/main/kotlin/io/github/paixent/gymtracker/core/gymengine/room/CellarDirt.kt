package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.render.PURE_BLACK
import io.github.paixent.gymtracker.core.gymengine.render.mixColors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Feuchte Stellen, Laufspuren und Schimmel, die auch im renovierten Keller bleiben. */
internal class CellarDirt(private val width: Double, private val depth: Double, private val door: Doorway) {

    /** Vordere Kanten der Bodenplatte: Abrieb, Ausbrüche, Schimmel. [length] läuft entlang der Kante, die Höhe geht ins Minus. */
    fun slabEdge(edge: Surface, underside: Surface, length: Double, r: SeededRandom) {
        edge.rectangle(0.0, -0.05, length, 0.0, 0x0E100E)
        edge.rectangle(0.0, -0.09, length, -0.05, 0x575A50, 0.7)
        repeat(times(length * 6)) {
            val x = r.next() * length * 0.98
            val z = -0.14 - r.next() * 0.25
            val s = 0.03 + r.next() * 0.06
            val chip = outline(x, z, x + s, z + 0.01, x + s * 0.8, z - 0.03, x + s * 0.2, z - 0.035)
            edge.paint(chip, if (r.next() < 0.5) 0x3C3E38 else 0x121410, 0.7)
        }
        Mould((length * 9).toInt(), 0.35, 0.6, 0.05, flatness = 0.35).paint(underside::paint, r) { it * length to -0.13 }
    }

    /** Farbe, die aus dem Streifen gelaufen ist. */
    fun paintDrips(right: Surface, accent: Int) {
        for ((t, z, l) in PAINT_DRIPS) {
            val x = t * width
            val drip = outline(x - 0.02, z, x + 0.02, z, x + 0.013, z - l * 0.8, x, z - l, x - 0.012, z - l * 0.8)
            right.paint(drip, mixColors(accent, 0x10140C, 0.12), 0.85)
        }
    }

    fun walls(left: Surface, right: Surface, r: SeededRandom) {
        dampFoot(left, depth, 0.34, 0.36, 0x181C14, r)
        dampFoot(right, width, 0.22, 0.3, 0x0F110B, r)
        val runs = ArrayList<Pair<Double, Double>>()
        var y = 0.55
        while (y < depth) {
            if (y < door.fromY - 0.2 || y > door.toY + 0.2) runs += y to 1.1 + r.next() * 0.8
            y += 1.35 + r.next() * 0.5
        }
        for ((at, l) in runs) waterRun(left, at, l, 0.07 + r.next() * 0.08)
        right.rectangle(0.0, WALL_HEIGHT - 0.4, width, WALL_HEIGHT, PURE_BLACK, 0.18)
        wallMould(left, right, runs.map { it.first }, r)
    }

    /** Aufsteigende Feuchte mit hellem Salzrand. */
    private fun dampFoot(wall: Surface, length: Double, from: Double, amount: Double, color: Int, r: SeededRandom) {
        val top = ArrayList<Pair<Double, Double>>()
        var x = 0.0
        while (x <= length + 0.01) {
            top += x to from + r.next() * amount
            x += 0.25
        }
        fun shape(points: List<Pair<Double, Double>>): Outline = outline(points.size) { points[it] }
        wall.paint(shape(top + top.map { (a, z) -> a to z + 0.035 }.reversed()), 0x9A9C8A, 0.22)
        wall.paint(shape(listOf(0.0 to 0.0, length to 0.0) + top.reversed()), color, 0.46)
    }

    private fun waterRun(wall: Surface, y: Double, l: Double, w: Double) {
        val top = 2.62
        val outer = outline(
            y - w, top, y + w, top, y + w * 0.7, top - l * 0.5, y + w * 0.2, top - l, y - w * 0.2, top - l * 0.92, y - w * 0.8, top - l * 0.4,
        )
        wall.paint(outer, 0x161A12, 0.38)
        val inner = outline(y - w * 0.5, top, y + w * 0.6, top, y + w * 0.35, top - l * 0.45, y, top - l * 0.8, y - w * 0.3, top - l * 0.4)
        wall.paint(inner, 0x344325, 0.42)
    }

    private fun wallMould(left: Surface, right: Surface, runs: List<Double>, r: SeededRandom) {
        val h = WALL_HEIGHT
        Mould(230, 0.46, 0.66, base = 0.5).paint(left::paint, r) { 0.05 to it * h }
        Mould(230, 0.46, 0.68, base = 0.5).paint(right::paint, r) { 0.05 to it * h }
        Mould(80, 0.8, 0.62, base = 0.55).paint(left::paint, r) { 0.2 to 0.1 }
        Mould(80, 0.85, 0.66, base = 0.55).paint(right::paint, r) { 0.2 to 0.1 }
        Mould(60, 0.55, 0.5).paint(left::paint, r) { 0.3 to 2.75 }
        Mould(60, 0.7, 0.6).paint(right::paint, r) { 0.3 to 2.95 }
        Mould((depth * 37).toInt(), 0.36, 0.66, base = 0.45, flatness = 0.8).paint(left::paint, r) { it * depth to 0.05 }
        Mould((width * 32).toInt(), 0.3, 0.66, base = 0.4, flatness = 0.8).paint(right::paint, r) { it * width to 0.05 }
        Mould((depth * 15).toInt(), 0.17, 0.5, 0.035, 0.2, 0.9).paint(left::paint, r) { it * depth to 2.62 }
        for (y in runs) Mould(40, 0.16, 0.55, 0.04, 0.3).paint(left::paint, r) { y + (it - 0.5) * 0.2 to 2.55 - it }
        Mould(110, 0.55, 0.6, base = 0.5).paint(right::paint, r) { width - 0.3 to 0.3 + it * 2.4 }
        Mould(45, 0.3, 0.5).paint(right::paint, r) { width * 0.33 + it * 0.5 to 2.95 - it * 0.5 }
        Mould(36, 0.3, 0.5).paint(right::paint, r) { width * 0.79 to 3.0 - it * 0.5 }
    }

    /** Boden: abgelaufene Stellen, Kratzer, Pfützen, Gully, Schimmel an den Rändern und in den Fugen. */
    fun floor(floor: Surface, lamp: Lamp, hasTileJoints: Boolean, r: SeededRandom) {
        val sx = width / 8
        val sy = depth / 8
        for (p in WORN_SPOTS) {
            floor.paint(blob(r, p[0] * sx, p[1] * sy, p[2], p[3], 14, 0.3), 0x868A7E, 0.07)
            floor.paint(blob(r, p[0] * sx, p[1] * sy, p[2] * 0.6, p[3] * 0.6, 12, 0.3), 0x868A7E, 0.08)
        }
        repeat(times(width * depth * 0.5)) { scratch(floor, r) }
        for (p in PUDDLES) puddle(floor, p[0] * sx, p[1] * sy, p[2], r)
        val drainX = Math.round(width * 0.5) + 0.05
        val drainY = Math.round(depth * 0.66) + 0.05
        drain(floor, drainX, drainY)
        darkEdges(floor, r)
        Mould((depth * 24).toInt(), 0.28, 0.55, base = 0.35).paint(floor::paint, r) { 0.05 to it * depth }
        Mould((width * 21).toInt(), 0.26, 0.55, base = 0.35).paint(floor::paint, r) { it * width to 0.05 }
        Mould(110, 0.9, 0.6, base = 0.5).paint(floor::paint, r) { 0.25 to 0.25 }
        if (hasTileJoints) jointMould(floor, lamp, r)
        Mould(46, 0.13, 0.5, 0.034, 0.2).paint(floor::paint, r) { drainX + cos(it * 6.28) * 0.24 to drainY + sin(it * 6.28) * 0.24 }
    }

    private fun scratch(floor: Surface, r: SeededRandom) {
        val x = 0.4 + r.next() * (width - 1)
        val y = 0.6 + r.next() * (depth - 1.2)
        val a = r.next() * 6.28
        val l = 0.12 + r.next() * 0.34
        val bend = (r.next() - 0.5) * 0.5
        val w = 0.008 + r.next() * 0.012
        fun px(t: Double) = x + cos(a) * l * t - sin(a) * bend * l * t * t
        fun py(t: Double) = y + sin(a) * l * t + cos(a) * bend * l * t * t
        val out = ArrayList<Double>()
        for (t in listOf(0.0, 0.5, 1.0)) {
            out += px(t)
            out += py(t)
        }
        for (t in listOf(0.9, 0.5, 0.1)) {
            out += px(t) - sin(a) * w
            out += py(t) + cos(a) * w
        }
        floor.paint(out.toDoubleArray(), if (r.next() < 0.6) 0x151713 else 0x868A7E, 0.45)
    }

    private fun puddle(floor: Surface, x: Double, y: Double, s: Double, r: SeededRandom) {
        fun patch(k: Double, dx: Double, dy: Double, color: Int, alpha: Double) =
            floor.paint(blob(r, x + dx, y + dy, s * k, s * k * 0.8, 14, 0.35), color, alpha)
        patch(1.0, 0.0, 0.0, 0x0A0E09, 0.26)
        patch(0.68, 0.0, 0.0, 0x0A0E09, 0.32)
        patch(0.26, s * 0.12, s * 0.16, 0x97A78C, 0.2)
        patch(0.12, -s * 0.2, s * 0.1, 0xB9C6A8, 0.26)
    }

    private fun drain(floor: Surface, x: Double, y: Double) {
        floor.rectangle(x - 0.17, y - 0.17, x + 0.17, y + 0.17, 0x73766B)
        floor.rectangle(x - 0.14, y - 0.14, x + 0.14, y + 0.14, 0x0A0C09)
        for (i in 0 until 4) floor.rectangle(x - 0.14, y - 0.115 + i * 0.07, x + 0.14, y - 0.095 + i * 0.07, 0x81857A)
    }

    private fun darkEdges(floor: Surface, r: SeededRandom) {
        fun edge(length: Double, point: (along: Double, away: Double) -> Pair<Double, Double>): Outline {
            val points = arrayListOf(0.0 to 0.0)
            var t = 0.0
            while (t <= length) {
                points += point(t, 0.07 + r.next() * 0.16)
                t += 0.3
            }
            points += point(length, 0.0)
            return outline(points.size) { points[it] }
        }
        val alongLeft = edge(depth) { along, away -> away to along }
        val alongRight = edge(width) { along, away -> along to away }
        floor.paint(alongLeft, 0x0B0D09, 0.55)
        floor.paint(alongRight, 0x0B0D09, 0.55)
    }

    private fun jointMould(floor: Surface, lamp: Lamp, r: SeededRandom) {
        repeat(times(width * depth * 0.7)) {
            val isAlongY = r.next() < 0.5
            val joint = floor(r.next() * (if (isAlongY) width else depth) + 0.5)
            val along = r.next() * (if (isAlongY) depth else width)
            val x = if (isAlongY) joint else along
            val y = if (isAlongY) along else joint
            // im hellen Lichtkreis bleibt der Boden sauber
            if (abs(x - lamp.x) + abs(y - lamp.y) < 2.4 * lamp.scale) return@repeat
            Mould(7, 0.05, 0.55, 0.03, base = 0.0).paint(floor::paint, r) {
                if (isAlongY) x to y + it * 0.5 else x + it * 0.5 to y
            }
        }
    }

    private companion object {
        val PAINT_DRIPS = listOf(
            Triple(0.43, 1.3, 0.34), Triple(0.61, 1.3, 0.2), Triple(0.76, 1.3, 0.42), Triple(0.87, 1.3, 0.25), Triple(0.503 + 0.01, 1.74, 0.22),
        )

        // x, y in einem Raum von 8 x 8, dann die Größe
        val WORN_SPOTS = listOf(
            doubleArrayOf(5.6, 2.2, 0.9, 0.7), doubleArrayOf(5.9, 4.2, 0.8, 1.1), doubleArrayOf(2.6, 3.6, 0.6, 1.0), doubleArrayOf(4.6, 5.0, 1.1, 0.6),
        )
        val PUDDLES = listOf(
            doubleArrayOf(4.1, 5.4, 0.62), doubleArrayOf(0.9, 1.0, 0.75), doubleArrayOf(2.7, 6.0, 0.3), doubleArrayOf(7.3, 1.5, 0.5),
            doubleArrayOf(7.1, 4.8, 0.34),
        )
    }
}
