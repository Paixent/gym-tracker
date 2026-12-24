package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import io.github.paixent.gymtracker.core.gymengine.geometry.mapPoints
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Boden, solange er nicht erneuert ist: Risse, ausgebrochene Löcher, Brocken. */
internal class RunDownFloor(private val floor: Surface, private val width: Double, private val depth: Double, private val door: Doorway) {
    private class Hole(val x: Double, val y: Double, val size: Double)

    fun paint() {
        val r = SeededRandom(641)
        val area = width * depth
        floor.rectangle(0.0, 0.0, width, depth, 0x625C4C)
        repeat(times(area * 0.9)) {
            val patch = blob(r, r.next() * width, r.next() * depth, 0.3 + r.next() * 0.8, 0.25 + r.next() * 0.7, 13)
            floor.paint(patch, if (r.next() < 0.6) 0x38332A else 0x867E69, 0.16 + r.next() * 0.16)
        }
        repeat(times(area * 6)) {
            val x = r.next() * width
            val y = r.next() * depth
            val s = 0.012 + r.next() * 0.03
            floor.paint(outline(x, y, x + s, y + s * 0.3, x + s * 0.6, y + s), if (r.next() < 0.5) 0x2A261D else 0xA0987F, 0.7)
        }
        repeat(times(area * 0.14)) {
            val x = r.next() * width
            val y = r.next() * depth
            val s = 0.25 + r.next() * 0.4
            floor.paint(blob(r, x, y, s, s * 0.8, 14), 0x15130E, 0.4)
            floor.paint(blob(r, x, y, s * 0.6, s * 0.5, 12), 0x0C0B08, 0.4)
        }
        val cracks = ArrayList<Outline>()
        repeat(times(area * 0.36)) { crack(r, r.next() * width, r.next() * depth, r.next() * 6.28, 1.0 + r.next() * 1.5, 0.05, cracks) }
        for (c in cracks) {
            floor.paint(c.mapPoints { x, y -> x + 0.016 to y + 0.016 }, 0x9C947C, 0.45)
            floor.paint(c, 0x14110B, 0.95)
        }
        holes(r, area * 0.15)
    }

    private fun holes(r: SeededRandom, wanted: Double) {
        val holes = ArrayList<Hole>()
        var tries = 0
        while (tries++ < 300 && holes.size < wanted) {
            val s = 0.2 + r.next() * 0.34
            val x = 0.5 + r.next() * (width - 1)
            val y = 0.5 + r.next() * (depth - 1)
            // vor der Tür und am Gully bleibt der Boden heil
            if (distance(x, y, 0.5, door.middleY) < 1 || distance(x, y, width * 0.5, depth * 0.66) < 0.9) continue
            if (holes.any { distance(x, y, it.x, it.y) < it.size + s + 0.5 }) continue
            holes += Hole(x, y, s)
            hole(r, x, y, s)
        }
    }

    /** Helle Bruchkante, dunkle Tiefe, Kies und Bewehrung am Grund, Brocken ringsum. */
    private fun hole(r: SeededRandom, x: Double, y: Double, s: Double) {
        val edge = blob(r, x, y, s, s * 0.8, 13, 0.32)
        fun ring(k: Double, shift: Double) = edge.mapPoints { a, b -> x + (a - x) * k + shift to y + (b - y) * k + shift }
        floor.paint(ring(1.12, 0.0), 0xA79F87)
        floor.paint(ring(1.0, 0.0), 0x3A3225)
        floor.paint(ring(0.84, 0.05), 0x1C1710)
        repeat(9) {
            val a = r.next() * 6.28
            val d = sqrt(r.next()) * s * 0.55
            val g = 0.02 + r.next() * 0.04
            val pebble = blob(r, x + 0.05 + cos(a) * d, y + 0.05 + sin(a) * d * 0.8, g, g * 0.8, 6)
            floor.paint(pebble, if (r.next() < 0.5) 0x57503F else 0x3B3427)
        }
        if (s > 0.36) {
            for (o in listOf(-0.09, 0.07)) {
                floor.paint(outline(x - s * 0.6, y + o, x + s * 0.62, y + o + 0.03, x + s * 0.62, y + o + 0.055, x - s * 0.6, y + o + 0.025), 0x7A4526)
            }
        }
        repeat(7) {
            val a = r.next() * 6.28
            val d = s * (1.15 + r.next() * 0.7)
            chip(floor, r, x + cos(a) * d, y + sin(a) * d * 0.8, 0.025 + r.next() * 0.05, 0x9A937D)
        }
    }

    /** Putzbrocken am Fuß der Wände. */
    fun plasterCrumbs() {
        val r = SeededRandom(77)
        repeat(times((width + depth) * 5)) {
            val isAlongRight = r.next() < 0.5
            val along = r.next() * (if (isAlongRight) width else depth)
            val away = 0.05 + r.next() * r.next() * 0.42
            if (!isAlongRight && along > door.fromY - 0.1 && along < door.toY + 0.1) return@repeat
            val x = if (isAlongRight) along else away
            val y = if (isAlongRight) away else along
            chip(floor, r, x, y, 0.018 + r.next() * 0.045, if (r.next() < 0.2) 0x7E5642 else 0xA19A84)
        }
    }

    /** Ausgebrochene Vorderkanten der Bodenplatte. */
    fun brokenEdges(painter: FlatPainter, target: Drawing) {
        val r = SeededRandom(415)
        breaks(r, painter, target, depth, front = { u, z -> Vec3(width, u, z) }, top = { u, d -> Vec3(width - d, u, 0.0) })
        breaks(r, painter, target, width, front = { u, z -> Vec3(u, depth, z) }, top = { u, d -> Vec3(u, depth - d, 0.0) })
    }

    private fun breaks(
        r: SeededRandom, painter: FlatPainter, target: Drawing, length: Double,
        front: (Double, Double) -> Vec3, top: (Double, Double) -> Vec3,
    ) {
        var u = 0.4 + r.next() * 0.5
        while (u < length - 0.6) {
            val w = 0.2 + r.next() * 0.35
            val d = 0.08 + r.next() * 0.12
            val z = 0.12 + r.next() * 0.16
            painter.polygon(target, listOf(top(u, 0.0), top(u + w * 0.2, d * 0.8), top(u + w * 0.6, d), top(u + w, 0.0)), 0x2B261B)
            val gap = listOf(front(u + w * 0.15, -z * 0.7), front(u + w * 0.55, -z), front(u + w * 0.9, -z * 0.5))
            painter.polygon(target, listOf(front(u, 0.0)) + gap + front(u + w, 0.0), 0x14110B)
            painter.polygon(target, gap + front(u + w * 0.55, -z - 0.03), 0x7E7763)
            u += 1 + r.next() * 1.4
        }
    }
}

/** Brocken aus Putz oder Beton: unten dunkel, oben hell. */
private fun chip(target: Surface, r: SeededRandom, x: Double, y: Double, s: Double, color: Int) {
    val b = blob(r, x, y, s, s * 0.75, 6, 0.4)
    target.paint(b.mapPoints { u, v -> u + s * 0.28 to v + s * 0.28 }, 0x12100B, 0.75)
    target.paint(b, color)
}
