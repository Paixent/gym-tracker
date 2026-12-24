package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.Group
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Eine Gewichtsscheibe auf der Stange. */
internal class PlateSpec(val radius: Double, val width: Double, val material: Material)

/**
 * Baut ein Gerät im eigenen Koordinatensystem: x entlang der ersten Seite der Grundfläche, y entlang der zweiten, z nach oben, alles in Feldern.
 * Kennt [style] und [level] und damit Farbdetails und Gebrauchsspuren.
 */
internal class ItemBuilder(val style: RoomStyle, val level: Int) {
    val build = SolidBuilder()
    val solids: List<Solid> get() = build.solids
    val isKeller = style == RoomStyle.KELLER

    /** Akzentfarbe ab Stufe 3, vorher [before]. */
    fun accentFrom3(before: Material): Material = if (level > 2) ACCENT else before

    // aufgemalte Rechtecke

    fun onTop(s: Solid, x0: Double, y0: Double, x1: Double, y1: Double, z: Double, paint: Paint, alpha: Double = 1.0) =
        s.paint(listOf(Vec3(x0, y0, z), Vec3(x1, y0, z), Vec3(x1, y1, z), Vec3(x0, y1, z)), Vec3.Z, paint, alpha)

    /** Auf der Seite mit fester Tiefe [y]. */
    fun onFront(s: Solid, x0: Double, z0: Double, x1: Double, z1: Double, y: Double, paint: Paint, normal: Vec3 = Vec3.Y) =
        s.paint(listOf(Vec3(x0, y, z0), Vec3(x1, y, z0), Vec3(x1, y, z1), Vec3(x0, y, z1)), normal, paint)

    /** Auf der Seite mit festem [x]. */
    fun onSide(s: Solid, y0: Double, z0: Double, y1: Double, z1: Double, x: Double, paint: Paint, normal: Vec3 = Vec3.X) =
        s.paint(listOf(Vec3(x, y0, z0), Vec3(x, y1, z0), Vec3(x, y1, z1), Vec3(x, y0, z1)), normal, paint)

    /** Rechteck um [center] mit den halben Seiten [u] und [v]. */
    fun rectangle(s: Solid, center: Vec3, u: Vec3, v: Vec3, normal: Vec3, paint: Paint) =
        s.paint(listOf(center - u - v, center + u - v, center + u + v, center - u + v), normal, paint)

    // Bauteile

    /** Gewichtsscheibe mit [axis] als Achse. */
    fun plate(center: Vec3, axis: Vec3, radius: Double, thickness: Double, material: Material, seed: Int) {
        val s = build.rod(center + axis * (-thickness / 2), center + axis * (thickness / 2), radius, material, corners = 28)
        if (!isKeller) {
            val discs = listOf(Disc(radius * 0.8, material.tone(2)), Disc(radius * 0.74, material.lit), Disc(radius * 0.24, STEEL.lit))
            build.caps(s, discs, corners = 24)
            return
        }
        val discs = listOf(
            Disc(radius * 0.97, RAW.tone(2)),
            Disc(radius * 0.9, material.tone(1)),
            Disc(radius * 0.7, material.tone(2)),
            Disc(radius * 0.62, material.tone(0)),
            Disc(radius * 0.56, material.tone(1)),
            Disc(radius * 0.25, RAW.tone(1)),
            Disc(radius * 0.12, RAW.tone(2)),
        )
        build.caps(s, discs, corners = 22)
        if (level < 3) chipRim(s, axis, radius, SeededRandom(seed * 331 + 7))
    }

    /** Zwei Stellen, an denen der Lack am Rand der Scheibe abgeplatzt ist. */
    private fun chipRim(plate: Solid, axis: Vec3, radius: Double, random: SeededRandom) {
        val (u, w) = build.sideAxes(axis)
        val center = plate.axis!!.to + axis * 0.003
        repeat(2) {
            val a = random.next() * 6.28
            val b = 0.1 + random.next() * 0.12
            val k = 0.05 + random.next() * 0.07
            fun rim(t: Double, f: Double) = center + (u * (radius * f * cos(t)) + w * (radius * f * sin(t)))
            val chip = listOf(rim(a - b, 0.99), rim(a, 0.995), rim(a + b, 0.99), rim(a + b * 0.4, 0.93 - k * 0.4), rim(a - b * 0.3, 0.92 - k))
            plate.paint(chip, axis, RAW.tone(0))
        }
    }

    /** Polster: Stufe 1 gerissen und geklebt, Stufe 2 mit Naht, Stufe 3 mit Streifen in der Akzentfarbe. */
    fun cushion(center: Vec3, u: Vec3, v: Vec3, thickness: Vec3, seed: Int, corner: Double = 0.08, level: Int = this.level) {
        val s = build.pad(center, u, v, thickness, PAD, corner)
        val up = thickness.normalized()
        val top = center + up * (thickness.length / 2 + 0.002)
        fun at(a: Double, b: Double) = top + (u * a + v * b)
        fun stripe(b: Double, half: Double, paint: Paint) =
            s.paint(listOf(at(-0.9, b - half), at(0.9, b - half), at(0.9, b + half), at(-0.9, b + half)), up, paint)
        if (level == 3) {
            for (b in listOf(-0.62, 0.62)) stripe(b, 0.07, ACCENT.lit)
            return
        }
        if (level == 2) {
            for (b in listOf(-0.7, 0.7)) stripe(b, 0.025, PAD.tone(0))
            return
        }
        if (!isKeller) return
        val random = SeededRandom(seed * 97 + 5)
        val a = -0.5 + random.next() * 0.9
        val b = -0.4 + random.next() * 0.5
        s.paint(listOf(at(a, b), at(a + 0.34, b + 0.06), at(a + 0.33, b + 0.36), at(a - 0.01, b + 0.3)), up, TAPE.tone(1))
        repeat(3) {
            val x = -0.7 + random.next() * 1.2
            val y = -0.7 + random.next() * 1.2
            s.paint(listOf(at(x, y), at(x + 0.14, y + 0.07), at(x + 0.3, y + 0.05), at(x + 0.15, y + 0.12)), up, PAD.tone(2))
        }
    }

    /** Beladene Stange. Ab [half] beginnt die Hülse, die Scheiben stehen von innen nach außen. */
    fun barbell(center: Vec3, direction: Vec3, half: Double, end: Double, plates: List<PlateSpec>) {
        fun at(t: Double) = center + direction * t
        build.grip(at(-half), at(half), 0.033, STEEL)
        if (isKeller) for (side in SIDES) build.grip(at(side * 0.34), at(side * min(0.62, half - 0.06)), 0.036, CHALK)
        for (side in SIDES) {
            build.rod(at(side * half), at(side * (half + 0.035)), 0.065, corners = 12)
            var t = half + 0.035
            plates.forEachIndexed { i, p ->
                plate(at(side * (t + p.width / 2)), direction * side, p.radius, p.width - 0.01, p.material, i + side.toInt() + 5)
                t += p.width
            }
            if (t < end) build.rod(at(side * t), at(side * end), 0.045, corners = 10)
        }
    }

    /**
     * Gewichtsblock aus [count] Platten. Die unteren [resting] bleiben liegen, der Rest gehört zu [group].
     * Mit [facesFront] sitzt die Markierung vorne, sonst an der Seite. Gibt die Höhe der Oberkante zurück.
     */
    fun weightStack(x0: Double, y0: Double, x1: Double, y1: Double, z: Double, count: Int, resting: Int, group: Group, facesFront: Boolean): Double {
        val mark = if (isKeller) FRAME.tone(2) else WHITE.lit
        for (i in 0 until count) {
            build.group = if (i < resting) Group.FIXED else group
            val z0 = z + i * 0.088
            val z1 = z0 + 0.072
            val plate = build.box(x0, y0, z0, x1, y1, z1, if (i == resting) PIN else STACK)
            val cx = (x0 + x1) / 2
            val cy = (y0 + y1) / 2
            if (facesFront) {
                onFront(plate, cx - 0.04, z0 + 0.02, cx + 0.04, z1 - 0.02, y1 + 0.001, mark)
            } else {
                onSide(plate, cy - 0.04, z0 + 0.02, cy + 0.04, z1 - 0.02, x1 + 0.001, mark)
            }
        }
        build.group = Group.FIXED
        return z + count * 0.088
    }

    // Gebrauchsspuren

    /** Abgeplatzter Lack und Rost auf allen Quadern aus [materials]. Bessere Stufen sind besser gepflegt. */
    fun wear(seed: Int, amount: Double = 1.0, materials: Set<Material> = WORN_MATERIALS) {
        if (!isKeller) return
        val random = SeededRandom(seed * 7919 + 13)
        val much = amount * WEAR_BY_LEVEL[level - 1]
        for (s in solids) {
            val b = s.bounds ?: continue
            if (s.material !in materials) continue
            wearFace(s, Vec3.X, Vec3.Y, Vec3.Z, Vec3(b.x1, b.y0, b.z0), b.y1 - b.y0, b.z1 - b.z0, much, random)
            wearFace(s, Vec3.Y, Vec3.X, Vec3.Z, Vec3(b.x0, b.y1, b.z0), b.x1 - b.x0, b.z1 - b.z0, much, random)
            wearFace(s, Vec3.Z, Vec3.X, Vec3.Y, Vec3(b.x0, b.y0, b.z1), b.x1 - b.x0, b.y1 - b.y0, much, random)
        }
    }

    private fun wearFace(
        s: Solid, normal: Vec3, u: Vec3, v: Vec3, corner: Vec3, width: Double, height: Double, amount: Double, random: SeededRandom,
    ) {
        if (width * height < 0.012) return
        val long = max(width, height)
        val short = min(width, height)
        val alongU = height <= width
        val origin = corner + normal * 0.0015
        fun at(a: Double, b: Double) = origin + (if (alongU) u * a + v * b else u * b + v * a)
        val isWood = s.material == WOOD
        val chips = floor(long * amount * 1.5 + random.next() * 1.2 * amount + 0.5).toInt()
        repeat(chips) {
            val l = min(long * 0.4, 0.05 + random.next() * 0.13)
            val h = min(short * 0.42, 0.014 + random.next() * 0.03)
            val a = random.next() * (long - l)
            val atEdge = random.next() < 0.5
            val shape = CHIP.map { (x, y) -> at(a + x * l, if (atEdge) y * h else short - y * h) }
            val paint = when {
                isWood -> WOOD.tone(2)
                random.next() < 0.72 -> RAW.tone(if (random.next() < 0.5) 1 else 2)
                else -> RUST.tone(1)
            }
            s.paint(shape, normal, paint)
        }
        if (!isWood && random.next() < 0.35 * amount) {
            val l = min(long * 0.5, 0.12 + random.next() * 0.2)
            val a = random.next() * (long - l)
            s.paint(RUST_PATCH.map { (x, y) -> at(a + x * l, y * short) }, normal, RUST.tone(1), 0.55)
        }
    }

    companion object {
        val SIDES = listOf(-1.0, 1.0)
        val WEAR_BY_LEVEL = doubleArrayOf(1.0, 0.5, 0.16, 0.1)
        private val WORN_MATERIALS = setOf(POST, COVER, FRAME, ACCENT, WOOD, IRON)
        private val CHIP = listOf(0.0 to 0.0, 1.0 to 0.0, 0.86 to 0.6, 0.55 to 1.0, 0.3 to 0.55, 0.12 to 0.8)
        private val RUST_PATCH = listOf(0.0 to 0.2, 0.4 to 0.1, 1.0 to 0.3, 0.9 to 0.75, 0.35 to 0.9)
    }
}
