package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.mean
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.solid.Axis
import io.github.paixent.gymtracker.core.gymengine.solid.Face
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Körperteile stehen in eigenen Koordinaten: x nach vorne, y nach links, z entlang des Knochens.

private val ROUNDING = listOf(60.0, 30.0, 0.0)

/** Glied der Länge [length] entlang z mit runden Enden. Ein flaches Ende ist ein Saum. */
internal fun SolidBuilder.capsule(
    length: Double, radii: Radii, scale: Double, material: Material, corners: Int = 12, flatStart: Boolean = false, flatEnd: Boolean = false,
): Solid {
    val d = Vec3.Z
    val end = Vec3(0.0, 0.0, length)
    val normal = ring(Vec3.ZERO, d, 1.0, corners)
    val rings = ArrayList<List<Vec3>>()
    val r1 = radii.start * scale
    val r2 = radii.end * scale
    for (e in if (flatStart) listOf(0.0) else ROUNDING) rings += ring(d * (-r1 * sin(radians(e))), d, r1 * cos(radians(e)), corners)
    for (e in if (flatEnd) listOf(0.0) else ROUNDING.reversed()) rings += ring(end + d * (r2 * sin(radians(e))), d, r2 * cos(radians(e)), corners)
    val s = loft(rings, material, listOf(d), ringNormals = rings.map { normal })
    s.axis = Axis(Vec3.ZERO, end)
    for (f in s.faces) {
        if (!f.isCap) continue
        val isFlat = if (f.normal.z < 0) flatStart else flatEnd
        if (!isFlat) f.cornerNormals = normal
    }
    return s
}

/** Runder Körper durch die Querschnitte [slices]. */
internal fun SolidBuilder.torsoPart(slices: List<Slice>, material: Material): Solid {
    val n = 16
    val rings = slices.map { s ->
        List(n) { i ->
            val t = (i + 0.5) / n * 2 * Math.PI
            Vec3(s.forward + s.halfDepth * cos(t), s.halfWidth * sin(t), s.z)
        }
    }
    return loft(rings, material, listOf(Vec3.Z), smooth = true).also { it.directions = listOf(Vec3.Z, Vec3.X, Vec3.Y) }
}

/** Schattiert wie eine Röhre: Der Anteil [amount] der Normalen entlang z fällt weg. So laufen Tongrenzen von der Brust in den Bauch durch. */
internal fun Solid.shadedLikeTube(amount: (Double) -> Double): Solid {
    for (f in faces) f.cornerNormals = f.cornerNormals?.map { n -> Vec3(n.x, n.y, n.z - n.z * amount(n.z)).normalized() }
    return this
}

/** Behält die Hälfte unter der Ebene durch [point] mit der Normalen [normal]. */
internal fun Solid.cutOff(point: Vec3, normal: Vec3): Solid {
    val kept = ArrayList<Face>()
    val rim = ArrayList<Vec3>()
    for (face in faces) {
        val p = face.points
        val normals = face.cornerNormals
        val corners = ArrayList<Vec3>()
        val cornerNormals = ArrayList<Vec3>()
        for (i in p.indices) {
            val j = (i + 1) % p.size
            val a = (p[i] - point) dot normal
            val b = (p[j] - point) dot normal
            if (a <= 0) {
                corners += p[i]
                if (normals != null) cornerNormals += normals[i]
            }
            if ((a <= 0) != (b <= 0)) {
                val t = a / (a - b)
                val q = p[i] + (p[j] - p[i]) * t
                corners += q
                rim += q
                if (normals != null) cornerNormals += normals[i] * (1 - t) + normals[j] * t
            }
        }
        if (corners.size > 2) kept += Face(corners, face.normal, cornerNormals.takeIf { normals != null })
    }
    if (rim.isNotEmpty()) {
        val c = rim.mean()
        val x = (rim[0] - c).normalized()
        val y = normal cross x
        kept += Face(rim.sortedBy { atan2((it - c) dot y, (it - c) dot x) }, normal)
    }
    faces = kept
    points = kept.flatMap { it.points }
    return this
}

/** Umriss der Sohle, x nach vorne. */
internal val SOLE_OUTLINE = listOf(
    -0.105 to -0.03, -0.075 to -0.058, 0.02 to -0.062, 0.13 to -0.07, 0.195 to -0.055, 0.225 to -0.022,
    0.225 to 0.022, 0.195 to 0.055, 0.13 to 0.07, 0.02 to 0.062, -0.075 to 0.058, -0.105 to 0.03,
)

/** Umriss des Schuhs am Knöchel. */
internal val ANKLE_OUTLINE = listOf(
    -0.09 to -0.024, -0.07 to -0.046, -0.03 to -0.054, 0.01 to -0.052, 0.045 to -0.04, 0.062 to -0.016,
    0.062 to 0.016, 0.045 to 0.04, 0.01 to 0.052, -0.03 to 0.054, -0.07 to 0.046, -0.09 to 0.024,
)

internal val HEAD_SLICES = listOf(
    Slice(-0.19, 0.055, 0.05, 0.035), Slice(-0.165, 0.1, 0.09, 0.02), Slice(-0.1, 0.14, 0.128, 0.005), Slice(0.0, 0.158, 0.145),
    Slice(0.08, 0.152, 0.14), Slice(0.14, 0.118, 0.108), Slice(0.185, 0.06, 0.055),
)
