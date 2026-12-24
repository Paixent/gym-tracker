package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.clippedToConvex
import io.github.paixent.gymtracker.core.gymengine.geometry.corners
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Was fest an den Wänden hängt: Türöffnung, Fenster, Rohre, Leitungen. [open] sind Arbeiten, die noch nicht erledigt sind. */
internal class Fixtures(
    private val painter: FlatPainter,
    private val target: Drawing,
    size: RoomSize,
    private val door: Doorway,
    private val lamp: Lamp,
    private val isKeller: Boolean,
    private val open: Set<Job>,
) {
    private val width = size.width.toDouble()
    private val depth = size.depth.toDouble()
    private val build = SolidBuilder()

    fun paint() {
        paintPassage()
        doorFrame()
        if (Job.ROHR in open) rustRuns(painter, target, depth, door)
        if (isKeller) {
            window()
            wastePipe()
            copperPipe()
            cablesAndChains()
        } else {
            lightStrip()
            clock()
        }
        for (s in build.solids) if (s.brightness == null) s.brightness = brightnessOf(s)
        painter.solids(target, build.solids)
    }

    /** An der Wand fällt das Licht schwächer ab als am Boden. */
    private fun brightnessOf(s: Solid): Double {
        if (!isKeller) return 1.0
        val x = (s.points.minOf { it.x } + s.points.maxOf { it.x }) / 2
        val y = (s.points.minOf { it.y } + s.points.maxOf { it.y }) / 2
        return lamp.brightnessAt(x, y) * 0.55 + 0.45
    }

    private fun onLeftWall(y0: Double, z0: Double, y1: Double, z1: Double, x: Double = 0.0) =
        listOf(Vec3(x, y0, z0), Vec3(x, y1, z0), Vec3(x, y1, z1), Vec3(x, y0, z1))

    /** Dunkler Gang hinter der offenen Tür. */
    private fun paintPassage() {
        val opening = onLeftWall(door.fromY, 0.0, door.toY, door.height)
        painter.polygon(target, opening, if (isKeller) 0x080A07 else 0x39423D)
        val window = painter.screen(opening)
        fun behind(points: List<Vec3>, color: Int, alpha: Double = 1.0) {
            val p = painter.screen(points).clippedToConvex(window)
            if (p.corners > 2) target.polygon(p, color, alpha)
        }
        val (y0, y1) = door.fromY to door.toY
        fun floor(length: Double) = listOf(Vec3(-length, y0, 0.0), Vec3(0.0, y0, 0.0), Vec3(0.0, y1, 0.0), Vec3(-length, y1, 0.0))
        val side = listOf(Vec3(-1.6, y0, 0.0), Vec3(0.0, y0, 0.0), Vec3(0.0, y0, door.height), Vec3(-1.6, y0, door.height))
        behind(floor(1.6), if (isKeller) 0x1E2119 else 0x59635D)
        behind(side, if (isKeller) 0x15180F else 0x4A544F)
        behind(floor(0.5), if (isKeller) 0x34372B else 0x6C7670, 0.7)
    }

    private fun doorFrame() {
        val material = if (Job.TUER in open) RUST else if (isKeller) FRAME else WHITE
        val top = door.height + 0.09
        build.box(0.0, door.fromY - 0.09, 0.0, 0.05, door.fromY, top, material)
        build.box(0.0, door.toY, 0.0, 0.05, door.toY + 0.09, top, material)
        build.box(0.0, door.fromY, door.height, 0.05, door.toY, top, material)
    }

    private fun window() {
        fun pane(y0: Double, z0: Double, y1: Double, z1: Double, color: Int) = painter.polygon(target, onLeftWall(y0, z0, y1, z1), color)
        val w = CellarWindow
        pane(w.Y0 - 0.09, w.Z0 - 0.09, w.Y1 + 0.09, w.Z1 + 0.07, 0x2B2D26)
        if (Job.FENSTER in open) {
            boardedWindow(build, painter, target)
            return
        }
        pane(w.Y0, w.Z0, w.Y1, w.Z1, 0x0F1412)
        pane(w.Y0 + 0.04, w.Z0 + 0.05, w.Y1 - 0.04, w.Z1, 0x2C3830)
        val shine = listOf(Vec3(0.0, w.Y0 + 0.04, w.Z0 + 0.22), Vec3(0.0, w.Y1 - 0.04, w.Z0 + 0.3), Vec3(0.0, w.Y1 - 0.04, w.Z1), Vec3(0.0, w.Y0 + 0.04, w.Z1))
        painter.polygon(target, shine, 0x435246, 0.8)
        pane(w.Y0 - 0.09, w.Z0 - 0.09, w.Y1 + 0.09, w.Z0 - 0.04, 0x7D7F72)
        for (i in 0 until 6) {
            val y = 0.8 + i * 0.148
            build.rod(Vec3(0.03, y, 1.98), Vec3(0.03, y, 2.44), 0.017, POST, corners = 8)
        }
        build.box(0.005, 0.7, 2.19, 0.05, 1.64, 2.225, POST)
    }

    /** Dickes Abwasserrohr unter der Decke und in der Ecke nach unten. */
    private fun wastePipe() {
        val isRusty = Job.ROHR in open
        val material = if (isRusty) RUSTY_PIPE else PIPE
        val from = build.solids.size
        fun pipe(a: Vec3, b: Vec3, radius: Double) = build.rod(a, b, radius, material, corners = 14)
        pipe(Vec3(0.13, 0.13, 2.8), Vec3(0.13, depth, 2.8), 0.085)
        pipe(Vec3(0.13, 0.13, 2.885), Vec3(0.13, 0.13, 0.0), 0.085)
        for (y in pipeJoints(depth)) {
            pipe(Vec3(0.13, y - 0.05, 2.8), Vec3(0.13, y + 0.05, 2.8), 0.108)
            build.box(0.0, y - 0.02, 2.88, 0.13, y + 0.02, 2.94, POST)
        }
        pipe(Vec3(0.13, 0.13, 1.12), Vec3(0.13, 0.13, 1.22), 0.108)
        pipe(Vec3(0.13, 0.13, 0.42), Vec3(0.13, 0.13, 0.5), 0.108)
        val r = SeededRandom(31)
        for (i in from until build.solids.size) {
            val s = build.solids[i]
            if (s.material == material && abs(s.axis!!.direction.y) > 0.9) growthOnPipe(s, if (isRusty) RUST_SPOTS else MOULD_COLORS, r)
        }
    }

    private fun growthOnPipe(pipe: Solid, colors: IntArray, r: SeededRandom) {
        val from = pipe.axis!!.from
        val to = pipe.axis!!.to
        val radius = (pipe.points[0] - from).length + 0.001
        repeat(34) {
            val y = r.next() * (to.y - from.y) + from.y
            val a = 0.9 + r.next() * 1.5
            val k = 0.03 + r.next() * 0.05
            fun at(y: Double, angle: Double) = Vec3(from.x + cos(angle) * radius, y, from.z + sin(angle) * radius)
            val spot = listOf(at(y, a - 0.3), at(y + k, a - 0.1), at(y + k * 0.8, a + 0.3), at(y - k * 0.4, a + 0.35), at(y - k * 0.7, a))
            pipe.paint(spot, Vec3(cos(a), 0.0, sin(a)).normalized(), Paint.fixed(colors[r.nextInt(5)]), 0.75)
        }
    }

    private fun copperPipe() {
        build.rod(Vec3(0.07, 0.3, 2.6), Vec3(0.07, depth, 2.6), 0.032, COPPER, corners = 8)
        build.rod(Vec3(0.07, 0.3, 2.6), Vec3(0.07, 0.3, 1.0), 0.032, COPPER, corners = 8)
        build.rod(Vec3(0.07, 0.3, 1.02), Vec3(0.17, 0.3, 1.02), 0.03, COPPER, corners = 8)
        val wheel = build.rod(Vec3(0.17, 0.3, 1.02), Vec3(0.19, 0.3, 1.02), 0.085, RED, corners = 12)
        build.caps(wheel, listOf(Disc(0.05, RED.tone(2))))
    }

    private fun cablesAndChains() {
        fun cable(a: Vec3, b: Vec3, radius: Double, material: Material = CABLE) = build.rod(a, b, radius, material, corners = 8)
        cable(Vec3(0.35, 0.03, 2.72), Vec3(width - 0.1, 0.03, 2.72), 0.016)
        cable(Vec3(0.35, 0.055, 2.66), Vec3(width - 0.1, 0.055, 2.66), 0.013)
        var x = 0.9
        while (x < width) {
            build.box(x - 0.03, 0.0, 2.63, x + 0.03, 0.08, 2.75, POST)
            x += 1.1
        }
        // Verteilerdose mit Schalter
        build.box(1.92, 0.0, 2.52, 2.1, 0.07, 2.8, FRAME)
        cable(Vec3(2.01, 0.03, 2.52), Vec3(2.01, 0.03, 1.52), 0.013)
        build.box(1.93, 0.0, 1.34, 2.09, 0.06, 1.54, FRAME)
        for ((cx, length) in listOf(0.8 to 1.25, 1.02 to 0.85)) {
            cable(Vec3(cx, 0.0, 2.5), Vec3(cx, 0.09, 2.5), 0.018, STEEL)
            for (i in 0 until times(length / 0.075)) {
                val z = 2.47 - i * 0.075
                if (i % 2 == 1) {
                    build.box(cx - 0.011, 0.028, z - 0.052, cx + 0.011, 0.078, z + 0.045, STACK)
                } else {
                    build.box(cx - 0.028, 0.042, z - 0.052, cx + 0.028, 0.064, z + 0.045, STACK)
                }
            }
        }
    }

    private fun lightStrip() {
        build.box(0.02, depth * 0.12, 2.6, 0.07, max(depth * 0.12 + 0.8, door.fromY - 0.4), 2.66, WHITE)
    }

    private fun clock() {
        val cx = width * 0.5
        val clock = build.rod(Vec3(cx, 0.0, 2.35), Vec3(cx, 0.06, 2.35), 0.26, FRAME, corners = 24)
        build.caps(clock, listOf(Disc(0.22, WHITE.tone(0))), corners = 22)
        for ((a, l) in listOf(1.1 to 0.11, -0.5 to 0.16)) {
            val dx = sin(a) * l
            val z = 2.35 + cos(a) * l
            val hand = listOf(Vec3(cx - 0.012, 0.064, 2.35), Vec3(cx + 0.012, 0.064, 2.35), Vec3(cx + 0.012 + dx, 0.064, z), Vec3(cx - 0.012 + dx, 0.064, z))
            clock.paint(hand, Vec3.Y, FRAME.tone(2))
        }
    }

    private companion object {
        val RUST_SPOTS = intArrayOf(0xC07A45, 0x2C160B, 0x8A4C26, 0x3B4E26, 0x1A0E07)
    }
}

/** Kellerfenster in der linken Wand. */
internal object CellarWindow {
    const val Y0 = 0.72
    const val Y1 = 1.62
    const val Z0 = 2.02
    const val Z1 = 2.42
}

/** Muffen am Abwasserrohr, dort tropft es auch. */
internal fun pipeJoints(depth: Double): List<Double> = buildList {
    var y = 2.1
    while (y < depth - 0.4) {
        add(y)
        y += 2.2
    }
}

/** Türblatt mit der Angel im Ursprung, entlang +y, die Außenseite zeigt in den Raum. */
internal fun doorLeaf(isKeller: Boolean, isOld: Boolean): List<Solid> {
    if (isOld) return rustyDoorLeaf()
    val build = SolidBuilder()
    val leaf = build.box(0.0, 0.0, 0.02, 0.045, 0.9, 2.04, if (isKeller) DOOR else WHITE)
    fun area(y0: Double, y1: Double, z0: Double, z1: Double, paint: Paint, alpha: Double = 1.0) =
        leaf.paint(listOf(Vec3(0.046, y0, z0), Vec3(0.046, y1, z0), Vec3(0.046, y1, z1), Vec3(0.046, y0, z1)), Vec3.X, paint, alpha)
    if (isKeller) {
        area(0.08, 0.82, 1.12, 1.92, DOOR.tone(0), 0.5)
        area(0.1, 0.8, 1.14, 1.9, DOOR.tone(2))
        area(0.08, 0.82, 0.12, 1.0, DOOR.tone(0), 0.5)
        area(0.1, 0.8, 0.14, 0.98, DOOR.tone(2))
        for (i in 0 until 4) area(0.28, 0.62, 1.56 + i * 0.07, 1.59 + i * 0.07, Paint.fixed(0x0A0C0A))
        area(0.0, 0.9, 0.02, 0.1, RUST.tone(1), 0.7)
        area(0.02, 0.2, 0.1, 0.2, RUST.tone(1), 0.6)
        area(0.6, 0.8, 0.6, 0.7, RUST.tone(2), 0.5)
    } else {
        area(0.24, 0.66, 1.05, 1.8, FRAME.tone(1))
        area(0.27, 0.63, 1.08, 1.77, Paint.fixed(0xA9C3C9))
        area(0.27, 0.45, 1.08, 1.77, Paint.fixed(0xC6D8DB))
    }
    build.box(0.046, 0.75, 0.98, 0.085, 0.79, 1.16, STEEL)
    return build.solids
}
