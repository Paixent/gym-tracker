package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Etwas, das am Rand herumliegt. Steht auf der Fläche ein Gerät, wird es weggelassen. */
internal class ClutterPiece(
    val job: Job,
    val x0: Double,
    val y0: Double,
    val x1: Double,
    val y1: Double,
    val drawing: Drawing,
    /** Hier fällt ein Tropfen in den Eimer, y entlang der linken Wand. */
    val dripY: Double? = null,
) {
    fun touches(x: Double, y: Double, width: Double, depth: Double): Boolean = x0 < x + width && x < x1 && y0 < y + depth && y < y1
}

/** Müll, Eimer und Pfützen, solange aufgeräumt und abgedichtet werden muss. */
internal class Clutter(private val painter: FlatPainter, private val width: Double, private val depth: Double, private val door: Doorway) {
    private val r = SeededRandom(1313)

    fun pieces(open: Set<Job>): List<ClutterPiece> {
        val out = ArrayList<ClutterPiece>()
        if (Job.ROHR in open) {
            for (y in pipeJoints(depth)) if (y <= door.fromY - 0.45 || y >= door.toY + 0.45) out += bucket(y)
        }
        if (Job.MUELL in open) for (place in trashPlaces()) out += trash(place)
        return out
    }

    private fun piece(under: (Drawing) -> Unit, build: SolidBuilder): Drawing {
        val out = Drawing()
        under(out)
        painter.shadow(out, build.solids, 0.4, width, depth)
        painter.solids(out, build.solids)
        return out
    }

    /** Eimer unter dem undichten Rohr, daneben eine Pfütze. */
    private fun bucket(y: Double): ClutterPiece {
        val x = 0.23
        val build = SolidBuilder()
        val bucket = build.rod(Vec3(x, y, 0.0), Vec3(x, y, 0.3), 0.13, ZINC, 0.175, 20)
        build.caps(bucket, listOf(Disc(0.155, Paint.fixed(0x16181A)), Disc(0.15, WATER.tone(1))))
        build.rod(Vec3(x, y, 0.2), Vec3(x, y, 0.225), 0.166, ZINC, 0.168, 20)
        val drawing = piece({ target ->
            fun water(x: Double, y: Double, rx: Double, ry: Double, corners: Int, color: Int, alpha: Double) {
                val shape = blob(r, x, y, rx, ry, corners, 0.3)
                painter.polygon(target, List(corners) { onFloor(shape[2 * it], shape[2 * it + 1]) }, color, alpha)
            }
            water(0.42, y + 0.08, 0.5, 0.72, 16, 0x0B1012, 0.45)
            water(0.44, y + 0.1, 0.38, 0.55, 16, 0x1E2C2E, 0.75)
            water(0.55, y + 0.28, 0.12, 0.2, 10, 0x7E9A98, 0.4)
            water(0.6, y - 0.14, 0.06, 0.12, 9, 0xA9C0BC, 0.4)
        }, build)
        return ClutterPiece(Job.ROHR, 0.0, y - 0.2, 0.42, y + 0.2, drawing, dripY = y)
    }

    private fun onFloor(x: Double, y: Double) = Vec3(max(0.0, x), max(0.0, y), 0.0)

    private enum class Trash { CARTONS, BAGS, TYRE, BOTTLES, SMALL }

    private class TrashPlace(val kind: Trash, val isAtLeftWall: Boolean, val along: Double)

    private fun trashPlaces(): List<TrashPlace> = buildList {
        add(TrashPlace(Trash.CARTONS, false, 1.25))
        add(TrashPlace(Trash.BAGS, true, 1.2))
        add(TrashPlace(Trash.TYRE, false, width - 1.15))
        add(TrashPlace(Trash.SMALL, true, depth - 0.42))
        var u = 2.6
        var i = 0
        while (u < width - 1.9) {
            add(TrashPlace(RIGHT_WALL_TRASH[i++ % 4], false, u))
            u += 1.75
        }
        u = 3.2
        i = 0
        while (u < door.fromY - 0.7) {
            add(TrashPlace(LEFT_WALL_TRASH[i++ % 3], true, u))
            u += 2.2
        }
    }

    private fun trash(place: TrashPlace): ClutterPiece {
        val isLeft = place.isAtLeftWall
        val u = place.along

        /** [along] an der Wand entlang, [away] von ihr weg. */
        fun at(along: Double, away: Double, z: Double = 0.0) = if (isLeft) Vec3(away, u + along, z) else Vec3(u + along, away, z)

        val build = SolidBuilder()
        when (place.kind) {
            Trash.CARTONS -> {
                val angle = if (isLeft) 1.57 else 0.0
                carton(build, at(-0.18, 0.34), 0.6, 0.46, 0.44, angle + 0.1)
                carton(build, at(-0.2, 0.33, 0.44), 0.42, 0.36, 0.3, angle - 0.22)
                carton(build, at(0.4, 0.42), 0.36, 0.34, 0.28, angle - 0.35, isOpen = true)
            }
            Trash.BAGS -> {
                rubbishBag(build, at(-0.14, 0.36), 1.0, BAG)
                rubbishBag(build, at(0.36, 0.42), 0.72, BLUE_BAG)
            }
            Trash.TYRE -> {
                tyre(build, at(0.0, 0.28, 0.36), (if (isLeft) Vec3(0.92, 0.12, 0.36) else Vec3(0.12, 0.92, 0.36)).normalized())
                bottle(build, at(0.42, 0.3), GLASS)
            }
            Trash.BOTTLES -> {
                bottle(build, at(-0.24, 0.24), GLASS)
                bottle(build, at(-0.08, 0.3), BROWN_GLASS)
                bottle(build, at(0.1, 0.22), GLASS)
                bottle(build, at(0.05, 0.56, 0.052), BROWN_GLASS, (if (isLeft) Vec3(0.4, 0.9, 0.0) else Vec3(0.9, 0.4, 0.0)).normalized())
            }
            Trash.SMALL -> {
                carton(build, at(0.1, 0.3), 0.36, 0.32, 0.26, if (isLeft) 1.75 else 0.2, isOpen = true)
                bottle(build, at(-0.2, 0.2), BROWN_GLASS)
                bottle(build, at(0.04, 0.62), GLASS)
            }
        }
        val drawing = piece({ target ->
            // Papier und Pappe am Boden
            for (i in 0 until 4) {
                val p = at((r.next() - 0.5) * 1.1, 0.5 + r.next() * 0.4)
                val a = r.next() * 3
                val s = 0.05 + r.next() * 0.05
                val scrap = List(4) { onFloor(p.x + cos(a + it * 1.57) * s, p.y + sin(a + it * 1.57) * s * 0.8) }
                painter.polygon(target, scrap, if (i % 2 == 1) 0xA7A490 else 0x8C7A55, 0.75)
            }
        }, build)
        val half = if (place.kind == Trash.CARTONS) 0.62 else 0.46
        return if (isLeft) {
            ClutterPiece(Job.MUELL, 0.0, u - half, 0.8, u + half, drawing)
        } else {
            ClutterPiece(Job.MUELL, u - half, 0.0, u + half, 0.8, drawing)
        }
    }

    /** Karton, um [angle] gedreht, mit Klebeband und nassem Fuß. */
    private fun carton(build: SolidBuilder, at: Vec3, w: Double, d: Double, h: Double, angle: Double, isOpen: Boolean = false) {
        val c = cos(angle)
        val s = sin(angle)
        fun p(u: Double, v: Double, z: Double) = Vec3(at.x + u * c - v * s, at.y + u * s + v * c, at.z + z)
        fun ring(z: Double) = listOf(p(-w / 2, -d / 2, z), p(w / 2, -d / 2, z), p(w / 2, d / 2, z), p(-w / 2, d / 2, z))
        val dx = Vec3(c, s, 0.0)
        val dy = Vec3(-s, c, 0.0)
        val box = build.loft(listOf(ring(0.0), ring(h)), CARTON, listOf(dx, dy, Vec3.Z))
        fun side(normal: Vec3, l: Double, on: (Double, Double) -> Vec3) {
            box.paint(listOf(on(-0.03, h), on(0.03, h), on(0.03, h * 0.72), on(-0.03, h * 0.72)), normal, Paint.fixed(ADHESIVE_TAPE), 0.7)
            val wet = listOf(
                on(-l / 2, 0.0), on(l / 2, 0.0), on(l / 2, h * 0.18), on(l * 0.1, h * 0.3), on(-l * 0.2, h * 0.16), on(-l / 2, h * 0.26),
            )
            box.paint(wet, normal, Paint.fixed(0x2B2011), 0.5)
        }
        side(dx, d) { v, z -> p(w / 2 + 0.001, v, z) }
        side(dy, w) { v, z -> p(v, d / 2 + 0.001, z) }
        if (!isOpen) {
            val tape = listOf(p(-w / 2, -0.03, h + 0.001), p(w / 2, -0.03, h + 0.001), p(w / 2, 0.03, h + 0.001), p(-w / 2, 0.03, h + 0.001))
            box.paint(tape, Vec3.Z, Paint.fixed(ADHESIVE_TAPE), 0.8)
            return
        }
        val rim = ring(h + 0.001)
        val inner = listOf(rim[0] + (dx + dy) * 0.012, rim[1], rim[2] - (dx + dy) * 0.012, rim[3])
        box.paint(inner, Vec3.Z, Paint.fixed(0x1A130A))
        build.leaf(listOf(p(w / 2, -d / 2, h), p(w / 2, d / 2, h), p(w / 2 + 0.16, d / 2 - 0.02, h - 0.07), p(w / 2 + 0.16, -d / 2 + 0.02, h - 0.07)), CARTON)
        build.leaf(listOf(p(-w / 2, d / 2, h), p(w / 2, d / 2, h), p(w / 2 - 0.02, d / 2 + 0.13, h - 0.1), p(-w / 2 + 0.02, d / 2 + 0.13, h - 0.1)), CARTON)
    }

    private fun rubbishBag(build: SolidBuilder, at: Vec3, s: Double, material: Material) {
        val dents = List(12) { 0.93 + r.next() * 0.12 }
        fun ring(radius: Double, z: Double) =
            List(12) { Vec3(at.x + cos(it * 0.5236) * radius * s * dents[it], at.y + sin(it * 0.5236) * radius * s * dents[it], z * s) }
        val bag = build.loft(listOf(ring(0.26, 0.0), ring(0.33, 0.1), ring(0.33, 0.24), ring(0.25, 0.4), ring(0.09, 0.52)), material, smooth = true)
        build.rod(Vec3(at.x, at.y, 0.52 * s), Vec3(at.x + 0.02, at.y, 0.64 * s), 0.035 * s, material, 0.085 * s, 8)
        for ((a, h) in listOf(0.55 to 0.3, 1.1 to 0.34, 0.1 to 0.2)) {
            val out = Vec3(cos(a), sin(a), 0.0)
            val across = Vec3(-out.y, out.x, 0.0)
            fun fold(u: Double, v: Double) =
                Vec3(at.x, at.y, (h + v) * s) + out * (0.335 * s - max(0.0, h + v - 0.24) * 0.5 * s) + across * (u * s)
            val shine = listOf(fold(-0.03, -0.09), fold(0.01, 0.0), fold(0.0, 0.09), fold(-0.045, 0.02))
            bag.paint(shine, (out + Vec3(0.0, 0.0, 0.3)).normalized(), material.tone(0), 0.8)
        }
    }

    private fun tyre(build: SolidBuilder, center: Vec3, axis: Vec3) {
        val tyre = build.rod(center + axis * -0.1, center + axis * 0.1, 0.37, TYRE, corners = 24)
        val rings = listOf(Disc(0.35, TYRE.tone(0)), Disc(0.325, TYRE.tone(1)), Disc(0.25, TYRE.tone(2)), Disc(0.215, Paint.fixed(0x060705)))
        build.caps(tyre, rings, corners = 24)
    }

    private fun bottle(build: SolidBuilder, at: Vec3, material: Material, axis: Vec3 = Vec3.Z) {
        build.rod(at, at + axis * 0.2, 0.052, material, corners = 12)
        build.rod(at + axis * 0.2, at + axis * 0.25, 0.052, material, 0.02, 12)
        build.rod(at + axis * 0.25, at + axis * 0.33, 0.02, material, corners = 10)
    }

    private companion object {
        const val ADHESIVE_TAPE = 0xB9A67E
        val RIGHT_WALL_TRASH = listOf(Trash.BOTTLES, Trash.BAGS, Trash.CARTONS, Trash.SMALL)
        val LEFT_WALL_TRASH = listOf(Trash.TYRE, Trash.CARTONS, Trash.BOTTLES)
    }
}
