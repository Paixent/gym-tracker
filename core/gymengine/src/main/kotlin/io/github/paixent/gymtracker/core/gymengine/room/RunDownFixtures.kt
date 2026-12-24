package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.box
import io.github.paixent.gymtracker.core.gymengine.geometry.corners
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import io.github.paixent.gymtracker.core.gymengine.geometry.insideOrNull
import io.github.paixent.gymtracker.core.gymengine.geometry.orOne
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Rostspuren unter den Muffen des undichten Rohrs. */
internal fun rustRuns(painter: FlatPainter, target: Drawing, depth: Double, door: Doorway) {
    val r = SeededRandom(58)
    for (joint in pipeJoints(depth)) {
        repeat(3) {
            val u = joint + (r.next() - 0.5) * 0.3
            val w = 0.02 + r.next() * 0.03
            val full = 0.5 + r.next() * 0.9
            val l = if (u > door.fromY - 0.15 && u < door.toY + 0.15) min(full, 0.45) else full
            fun at(y: Double, z: Double) = Vec3(0.002, y, z)
            val top = 2.72
            val run = listOf(at(u - w, top), at(u + w, top), at(u + w * 0.5, top - l * 0.8), at(u, top - l), at(u - w * 0.6, top - l * 0.7))
            painter.polygon(target, run, 0x6E3A1C, 0.6)
        }
    }
}

/** Blinde Scheibe mit Einschussloch, davor drei schief genagelte Bretter. */
internal fun boardedWindow(build: SolidBuilder, painter: FlatPainter, target: Drawing) {
    val r = SeededRandom(219)
    val w = CellarWindow
    val pane = Surface(painter, target, w.Y0, w.Z0, w.Y1, w.Z1) { y, z -> Vec3(0.002, y, z) }
    pane.rectangle(w.Y0, w.Z0, w.Y1, w.Z1, 0x2E2C20)
    repeat(9) {
        val dirt = blob(r, w.Y0 + r.next() * 0.9, w.Z0 + r.next() * 0.4, 0.14 + r.next() * 0.16, 0.08 + r.next() * 0.1, 10)
        pane.paint(dirt, if (r.next() < 0.5) 0x57523A else 0x17160F, 0.5)
    }
    pane.paint(blob(r, 1.05, 2.25, 0.12, 0.1, 8, 0.6), 0x050605)
    for (i in 0 until 9) {
        val a = i * 0.698
        val l = 0.2 + r.next() * 0.25
        val split = outline(1.05 + cos(a) * 0.08, 2.25 + sin(a) * 0.07, 1.05 + cos(a + 0.2) * l, 2.25 + sin(a + 0.2) * l)
        stroke(split, 0.014, 0xB4B49C, 0.7, pane::paint)
    }
    board(build, r, 0.045, 0.5, 2.12, 1.86, 2.06, 0.15)
    board(build, r, 0.075, 0.56, 2.27, 1.8, 2.42, 0.13)
    board(build, r, 0.105, 0.52, 2.5, 1.62, 2.1, 0.12)
}

/** Brett von (y0, z0) nach (y1, z1) mit Maserung und Nägeln. */
private fun board(build: SolidBuilder, r: SeededRandom, x: Double, y0: Double, z0: Double, y1: Double, z1: Double, height: Double) {
    val from = Vec3(x, y0, z0)
    val to = Vec3(x, y1, z1)
    val s = build.tube(from, to, 0.028, PLANK, height)
    s.brightness = 1.2
    val along = (to - from).normalized()
    val up = Vec3(0.0, -along.z, along.y)
    val l = distance(y0, z0, y1, z1)
    fun at(t: Double, u: Double) = Vec3(x + 0.0155, y0, z0) + along * t + up * u
    fun mark(t0: Double, t1: Double, u: Double, k: Double, paint: Paint, alpha: Double = 1.0) =
        s.paint(listOf(at(t0, u), at(t1, u + 0.004), at(t1, u + k), at(t0, u + k)), Vec3.X, paint, alpha)
    repeat(5) { mark(r.next() * l * 0.5, l * (0.5 + r.next() * 0.45), (r.next() - 0.5) * height * 0.7, 0.008, PLANK.tone(2), 0.7) }
    for (t in listOf(0.07, l - 0.09)) for (u in listOf(-0.25, 0.2)) mark(t, t + 0.024, u * height, 0.024, Paint.fixed(0x0B0A08))
}

/** Verrostete, verbeulte Tür. */
internal fun rustyDoorLeaf(): List<Solid> {
    val build = SolidBuilder()
    val r = SeededRandom(911)
    val leaf = build.box(0.0, 0.03, 0.05, 0.045, 0.87, 1.98, RUST)
    fun mark(shape: Outline, paint: Paint, alpha: Double = 1.0) {
        val p = shape.insideOrNull(0.03, 0.05, 0.87, 1.98) ?: return
        leaf.paint(List(p.corners) { Vec3(0.046, p[2 * it], p[2 * it + 1]) }, Vec3.X, paint, alpha)
    }
    // Reste vom alten Anstrich, dann der Rost, der sich durchfrisst
    mark(blob(r, 0.42, 1.55, 0.36, 0.34, 14, 0.4), DOOR.tone(1))
    mark(blob(r, 0.5, 0.85, 0.34, 0.36, 14, 0.4), DOOR.tone(1))
    mark(blob(r, 0.3, 1.1, 0.2, 0.3, 14, 0.4), DOOR.tone(1))
    mark(blob(r, 0.62, 0.35, 0.2, 0.18, 14, 0.4), DOOR.tone(1))
    for (i in 0 until 16) {
        val spot = blob(r, 0.05 + r.next() * 0.8, 0.1 + r.next() * 1.85, 0.03 + r.next() * 0.12, 0.03 + r.next() * 0.12, 9, 0.5)
        mark(spot, RUST.tone(i % 3), 0.85)
    }
    mark(box(0.03, 0.05, 0.87, 0.2), RUST.tone(2), 0.8)
    for (dent in listOf(Triple(0.33, 0.62, 0.15), Triple(0.62, 1.32, 0.11), Triple(0.24, 1.66, 0.09))) {
        val (y, z, s) = dent
        mark(blob(r, y, z, s, s, 11, 0.15), Paint.fixed(0x120A06), 0.55)
        mark(blob(r, y - s * 0.12, z - s * 0.22, s * 0.8, s * 0.72, 11, 0.15), DOOR.tone(0), 0.55)
        mark(blob(r, y, z + s * 0.1, s * 0.55, s * 0.5, 9, 0.15), RUST.tone(2), 0.6)
    }
    repeat(5) {
        val y = 0.1 + r.next() * 0.7
        val z = 0.5 + r.next() * 1.3
        val l = 0.2 + r.next() * 0.35
        mark(outline(y - 0.014, z, y + 0.014, z, y + 0.005, z - l, y - 0.005, z - l), RUST.tone(0), 0.8)
    }
    build.box(0.046, 0.74, 0.92, 0.08, 0.78, 1.08, RUST)
    return build.solids
}

/** Spinnweben in den oberen Ecken und eine Spinne. */
internal class Cobwebs(private val painter: FlatPainter, private val target: Drawing) {
    fun paint(width: Double, depth: Double) {
        val h = WALL_HEIGHT
        web(
            Vec3(0.02, 0.02, h),
            listOf(
                Vec3(0.0, 1.15, h - 0.03), Vec3(0.0, 0.85, 2.62), Vec3(0.0, 0.42, 2.3), Vec3(0.1, 0.1, 2.0),
                Vec3(0.42, 0.0, 2.3), Vec3(0.85, 0.0, 2.62), Vec3(1.15, 0.0, h - 0.03),
            ),
        )
        web(
            Vec3(0.01, depth - 0.02, h),
            listOf(Vec3(0.0, depth - 0.95, h - 0.02), Vec3(0.0, depth - 0.72, 2.6), Vec3(0.0, depth - 0.35, 2.32), Vec3(0.0, depth - 0.02, 2.2)),
        )
        web(
            Vec3(width - 0.02, 0.01, h),
            listOf(Vec3(width - 0.95, 0.0, h - 0.02), Vec3(width - 0.72, 0.0, 2.6), Vec3(width - 0.35, 0.0, 2.32), Vec3(width - 0.02, 0.0, 2.2)),
        )
        spider(width * 0.52)
    }

    private fun web(corner: Vec3, spokes: List<Vec3>) {
        fun at(i: Int, t: Double) = corner + (spokes[i] - corner) * t
        spokes.forEachIndexed { i, end ->
            thread(corner, end, 0.45, 0.5)
            if (i == 0) return@forEachIndexed
            for (t in listOf(0.3, 0.5, 0.7, 0.9)) {
                val a = at(i - 1, t)
                val b = at(i, t)
                val sagging = corner + ((a + b) * 0.5 - corner) * 0.9
                thread(a, sagging, 0.38, 0.42)
                thread(sagging, b, 0.38, 0.42)
            }
        }
    }

    /** Faden mit fester Breite auf dem Bildschirm. */
    private fun thread(from: Vec3, to: Vec3, width: Double, alpha: Double) {
        val x0 = painter.screenX(from)
        val y0 = painter.screenY(from)
        val x1 = painter.screenX(to)
        val y1 = painter.screenY(to)
        val l = distance(x1, y1, x0, y0).orOne()
        val nx = (y0 - y1) / l * width
        val ny = (x1 - x0) / l * width
        target.polygon(outline(x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny), 0xC9CBB8, alpha)
    }

    private fun spider(x: Double) {
        thread(Vec3(x, 0.05, WALL_HEIGHT), Vec3(x, 0.05, 2.65), 0.35, 0.5)
        val at = Vec3(x, 0.05, 2.62)
        val sx = painter.screenX(at)
        val sy = painter.screenY(at)
        for (i in 0 until 4) {
            for (side in listOf(-1, 1)) {
                val leg = outline(sx, sy - 0.5, sx + side * 3.4, sy - 3 + i * 2, sx + side * 3.8, sy - 2.4 + i * 2, sx, sy + 0.5)
                target.polygon(leg, 0x0B0C0A)
            }
        }
        target.polygon(outline(9) { sx + 1.7 * cos(it * 0.7) to sy + 2.1 * sin(it * 0.7) }, 0x0B0C0A)
    }
}
