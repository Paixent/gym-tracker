package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.box
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import io.github.paixent.gymtracker.core.gymengine.geometry.mapPoints
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.geometry.reversedOutline
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Wände, solange sie nicht verputzt sind: bröckelnder Putz über Ziegeln, Risse und Schmierereien. */
internal class RunDownWall(private val wall: Surface, private val length: Double, private val isRight: Boolean, private val door: Doorway) {
    private val r = SeededRandom(if (isRight) 1207 else 853)
    private val textX = max(2.25, length * 0.46)

    private class Area(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
        fun touches(o: Area) = x0 < o.x1 + 0.05 && o.x0 < x1 + 0.05 && y0 < o.y1 + 0.05 && o.y0 < y1 + 0.05
    }

    /** Stelle, an der der Putz abgefallen ist. */
    private class Hole(val x: Double, val y: Double, val radiusX: Double, val radiusY: Double, val area: Area, val shape: Outline)

    fun paint() {
        val holes = findHoles()
        wall.rectangle(0.0, 0.0, length, WALL_HEIGHT, 0x1B1713)
        for (h in holes) bricksIn(h)
        plaster(holes, 0x080604, 0.6, 0.0, -0.06)
        plaster(holes, if (isRight) 0xA59A80 else 0xADA68F, 1.0, 0.0)
        plaster(holes, if (isRight) 0x6C634E else 0x767260, 1.0, 0.028)
        repeat(times(length * 2.4)) {
            val stain = blob(r, r.next() * length, r.next() * WALL_HEIGHT, 0.2 + r.next() * 0.6, 0.15 + r.next() * 0.5, 11)
            wall.paint(stain, if (r.next() < 0.6) 0x3C3526 else 0x948B72, 0.1 + r.next() * 0.12)
        }
        cracks(holes)
        if (isRight) {
            write("SPORT IST", textX, 1.8, 0.34, 0.19, 0.265, 0.05)
            write("MORD", textX + 0.35, 1.15, 0.48, 0.32, 0.46, 0.066)
        } else {
            tallyMarks()
            sadFace()
        }
        wall.paint(outline(14) { i -> if (i < 2) i * length to 0.0 else length * (1 - (i - 2) / 11.0) to 0.18 + r.next() * 0.3 }, 0x14110B, 0.35)
    }

    private fun findHoles(): List<Hole> {
        // Schrift, Fenster, Zeichnung und Tür bleiben frei
        val taken = if (isRight) {
            arrayListOf(Area(textX - 0.15, 1.2, textX + 2.5, 2.25))
        } else {
            arrayListOf(Area(0.4, 1.75, 1.95, 2.65), Area(0.85, 1.0, 1.45, 1.6), Area(door.fromY - 0.2, -1.0, door.toY + 0.2, 2.35))
        }
        val holes = ArrayList<Hole>()
        val wanted = length * (if (isRight) 1.7 else 1.4)
        var tries = 0
        while (tries++ < 260 && holes.size < wanted) {
            val rx = 0.2 + r.next() * 0.62
            val ry = 0.16 + r.next() * 0.4
            val x = r.next() * length
            val y = if (r.next() < 0.5) r.next() * 0.4 else 0.6 + r.next() * 2.4
            val area = Area(x - rx * 1.2, y - ry * 1.2, x + rx * 1.2, y + ry * 1.2)
            if (taken.any { area.touches(it) }) continue
            taken += area
            holes += Hole(x, y, rx, ry, area, blob(r, x, y, rx, ry, 15, 0.3))
        }
        return holes
    }

    private fun bricksIn(hole: Hole) {
        val a = hole.area
        var j = floor(a.y0 / BRICK_H).toInt()
        while (j * BRICK_H < a.y1) {
            var i = floor(a.x0 / BRICK_W).toInt() - 1
            while (i * BRICK_W < a.x1) {
                brick(i * BRICK_W + (j and 1) * BRICK_W / 2 + 0.01, j * BRICK_H + 0.01)
                i++
            }
            j++
        }
    }

    private fun brick(x: Double, y: Double) {
        val color = BRICKS[r.nextInt(5)]
        if (r.next() < 0.07) return
        wall.rectangle(x, y, x + BRICK_W - 0.02, y + BRICK_H - 0.02, color)
        wall.rectangle(x, y + BRICK_H - 0.04, x + BRICK_W - 0.02, y + BRICK_H - 0.02, 0xA98468, 0.35)
        if (r.next() < 0.3) wall.paint(blob(r, x + r.next() * BRICK_W, y + 0.06, 0.07, 0.04, 6), 0x2B1C14, 0.6)
    }

    /** Die ganze Wand mit den Löchern darin. [grow] weitet die Löcher, damit an den Rändern eine helle Bruchkante bleibt. */
    private fun plaster(holes: List<Hole>, color: Int, alpha: Double, grow: Double, shiftY: Double = 0.0) {
        val shapes = arrayListOf(box(0.0, 0.0, length, WALL_HEIGHT))
        for (h in holes) {
            shapes += h.shape.mapPoints { x, y ->
                val l = distance(x, y, h.x, h.y).let { if (it == 0.0) 1.0 else it }
                x + (x - h.x) / l * grow to y + (y - h.y) / l * grow + shiftY
            }.reversedOutline()
        }
        wall.paintWithHoles(shapes, color, alpha)
    }

    private fun cracks(holes: List<Hole>) {
        val out = ArrayList<Outline>()
        for (h in holes) {
            repeat(2) {
                val a = r.next() * 6.28
                crack(r, h.x + cos(a) * h.radiusX * 0.9, h.y + sin(a) * h.radiusY * 0.9, a, 0.35 + r.next() * 0.8, 0.034, out)
            }
        }
        repeat(times(length / 1.7)) {
            crack(r, 0.5 + it * 1.7 + r.next(), 2.95 - r.next(), -1.9 + r.next() * 0.8, 1.1 + r.next(), 0.036, out)
        }
        for (c in out) wall.paint(c, 0x15120C, 0.9)
    }

    /** Gesprühte Buchstaben, jeder etwas verwackelt, manche mit herabgelaufener Farbe. */
    private fun write(text: String, x: Double, y: Double, height: Double, width: Double, step: Double, lineWidth: Double) {
        text.forEachIndexed { i, letter ->
            val lines = LETTERS[letter] ?: return@forEachIndexed
            val u = x + i * step
            val v = y + i % 2 * 0.03
            for (line in lines) {
                val points = line.mapPoints { a, b -> u + a * width + (r.next() - 0.5) * 0.015 to v + b * height + (r.next() - 0.5) * 0.015 }
                stroke(points, lineWidth, SPRAY, 1.0, wall::paint)
            }
            if (r.next() < 0.6) {
                stroke(outline(u + width * 0.5, v + height * 0.1, u + width * 0.5, v - 0.08 - r.next() * 0.2), 0.02, SPRAY, 0.8, wall::paint)
            }
        }
    }

    /** Zwei Fünferblöcke mit Kreide. */
    private fun tallyMarks() {
        for (shift in listOf(0.0, 0.42)) {
            val u = min(door.fromY - 0.25, 2.8) - shift
            for (i in 0 until 4) {
                stroke(outline(u - i * 0.075, 1.3 + r.next() * 0.03, u - i * 0.075 + 0.02, 1.58), 0.02, CHALK_COLOR, 0.75, wall::paint)
            }
            stroke(outline(u + 0.05, 1.36, u - 0.28, 1.53), 0.02, CHALK_COLOR, 0.75, wall::paint)
        }
    }

    private fun sadFace() {
        val x = 1.15
        val y = 1.32
        stroke(arc(x, y, 0.25, 0.3, 6.45, 18), 0.042, FACE_COLOR, 1.0, wall::paint)
        stroke(arc(x, y - 0.16, 0.11, 0.4, 2.75, 6), 0.036, FACE_COLOR, 1.0, wall::paint)
        for (eye in listOf(-0.085, 0.085)) stroke(outline(x + eye, y + 0.02, x + eye, y + 0.12), 0.036, FACE_COLOR, 1.0, wall::paint)
    }

    private companion object {
        const val BRICK_H = 0.155
        const val BRICK_W = 0.42
        const val SPRAY = 0xA5402F
        const val CHALK_COLOR = 0xC9C6B2
        const val FACE_COLOR = 0x3E5560
        val BRICKS = intArrayOf(0x7A513C, 0x865C45, 0x6A4532, 0x91684F, 0x5B3B2B)

        // Linienzüge in einem Kasten von 1 x 1, y nach oben
        val STEM = outline(0.0, 0.0, 0.0, 1.0)
        val BOW = outline(0.0, 1.0, 0.7, 1.0, 1.0, 0.78, 0.7, 0.5, 0.0, 0.5)
        val MIDDLE = outline(0.5, 1.0, 0.5, 0.0)
        val LETTERS: Map<Char, List<Outline>> = mapOf(
            'S' to listOf(outline(1.0, 0.86, 0.7, 1.0, 0.25, 1.0, 0.0, 0.78, 0.2, 0.55, 0.8, 0.45, 1.0, 0.22, 0.75, 0.0, 0.25, 0.0, 0.0, 0.15)),
            'P' to listOf(STEM, BOW),
            'R' to listOf(STEM, BOW, outline(0.35, 0.5, 1.0, 0.0)),
            'O' to listOf(outline(0.5, 1.0, 0.1, 0.82, 0.0, 0.5, 0.1, 0.18, 0.5, 0.0, 0.9, 0.18, 1.0, 0.5, 0.9, 0.82, 0.45, 1.0)),
            'T' to listOf(outline(0.0, 1.0, 1.0, 0.97), MIDDLE),
            'I' to listOf(MIDDLE),
            'M' to listOf(outline(0.0, 0.0, 0.06, 1.0, 0.5, 0.3, 0.94, 1.0, 1.0, 0.0)),
            'D' to listOf(STEM, outline(0.0, 1.0, 0.6, 0.92, 1.0, 0.5, 0.6, 0.06, 0.0, 0.0)),
        )
    }
}

/** Schimmelblüten und Wasserflecken, solange der Schimmel nicht weg ist. */
internal class MouldPatches(private val door: Doorway, private val width: Double, private val depth: Double) {
    fun leftWall(wall: Surface) {
        val r = SeededRandom(1709)
        leak(wall, r, door.fromY - 0.75, 2.6, 0.55, 0.6)
        bloom(wall, r, 0.25, 2.1, 0.62)
        bloom(wall, r, 1.75, 0.35, 0.6)
        bloom(wall, r, door.fromY - 0.45, 0.75, 0.38)
        bloom(wall, r, depth - 0.2, 2.5, 0.55)
        if (depth > 6) bloom(wall, r, depth * 0.42, 2.0, 0.5)
        if (depth > 8) bloom(wall, r, depth * 0.55, 0.4, 0.6)
    }

    fun rightWall(wall: Surface) {
        val r = SeededRandom(2203)
        leak(wall, r, width * 0.3, 2.65, 0.62, 0.6)
        leak(wall, r, width * 0.86, 2.75, 0.55, 0.55)
        bloom(wall, r, 0.3, 0.8, 0.72)
        bloom(wall, r, width * 0.45, 0.25, 0.55)
        bloom(wall, r, width * 0.63, 2.85, 0.5)
        bloom(wall, r, width - 0.25, 0.6, 0.6)
        if (width > 6) bloom(wall, r, width * 0.24, 1.7, 0.45)
        if (width > 8) bloom(wall, r, width * 0.72, 0.5, 0.6)
    }

    fun floor(floor: Surface) {
        val r = SeededRandom(3307)
        fun patch(x: Double, y: Double, radius: Double) {
            floor.paint(blob(r, x + 0.1, y + 0.1, radius * 1.35, radius * 1.2, 15), 0x0B0E08, 0.3)
            bloom(floor, r, x, y, radius, 0.85)
        }
        patch(0.55, 0.55, 0.95)
        patch(width * 0.52, 0.2, 0.5)
        patch(width - 0.35, 0.3, 0.55)
        patch(0.25, door.fromY - 0.8, 0.42)
        patch(0.3, depth - 0.35, 0.45)
        if (width > 6) patch(width * 0.74, 0.2, 0.45)
    }

    private fun bloom(target: Surface, r: SeededRandom, x: Double, y: Double, radius: Double, flatness: Double = 1.0) {
        target.paint(blob(r, x, y, radius * 1.05, radius * flatness, 15, 0.35), 0x10150B, 0.42)
        target.paint(blob(r, x, y, radius * 0.7, radius * 0.68 * flatness, 13, 0.35), 0x0C1008, 0.5)
        repeat(times(40 + radius * 130)) {
            val a = r.next() * 6.2832
            val d = sqrt(r.next()) * 1.18
            val s = (0.02 + r.next() * 0.05) * (1.3 - d * 0.6)
            val spot = blob(r, x + cos(a) * d * radius, y + sin(a) * d * radius * flatness, s, s * 0.8, 6, 0.4)
            val color = if (d > 0.72 && r.next() < 0.4) 0x8A9A63 else FUZZ[r.nextInt(5)]
            target.paint(spot, color, 0.62 + r.next() * 0.3)
        }
    }

    /** Wasser, das von oben durchgekommen ist: Ränder und Laufspuren. */
    private fun leak(wall: Surface, r: SeededRandom, x: Double, y: Double, radiusX: Double, radiusY: Double) {
        val edge = blob(r, x, y, radiusX, radiusY, 15, 0.25)
        fun ring(k: Double) = edge.mapPoints { a, b -> x + (a - x) * k to y + (b - y) * k + (if (k < 1) 0.03 else 0.0) }
        wall.paint(ring(1.0), 0x2B1F10, 0.55)
        wall.paint(ring(0.93), 0x7A6B4C, 0.4)
        wall.paint(ring(0.8), 0x2B1F10, 0.3)
        wall.paint(ring(0.74), 0x5E523A, 0.4)
        repeat(4) {
            val u = x + (r.next() - 0.5) * radiusX * 1.3
            val l = 0.4 + r.next() * 0.7
            val w = 0.025 + r.next() * 0.03
            val top = y - radiusY * 0.4
            wall.paint(outline(u - w, top, u + w, top, u + w * 0.4, top - l * 0.8, u, top - l, u - w * 0.5, top - l * 0.7), 0x1E170C, 0.45)
        }
    }

    private companion object {
        val FUZZ = intArrayOf(0x2C3C1C, 0x435829, 0x5D7437, 0x0F140A, 0x374A22)
    }
}
