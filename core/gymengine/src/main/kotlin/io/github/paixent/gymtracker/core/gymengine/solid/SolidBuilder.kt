package io.github.paixent.gymtracker.core.gymengine.solid

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.mean
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Baut aus Grundformen eine Liste konvexer Körper. */
internal class SolidBuilder {
    val solids = ArrayList<Solid>()

    /** Gruppe aller Körper, die ab jetzt dazukommen. */
    var group = Group.FIXED

    inline fun moving(group: Group, build: () -> Unit) {
        this.group = group
        build()
        this.group = Group.FIXED
    }

    fun add(solid: Solid): Solid {
        solid.group = group
        solids += solid
        return solid
    }

    /**
     * Körper durch Ringe mit gleich vielen Punkten, muss konvex sein. Mit [ringNormals] oder [smooth] laufen die Töne weich um ihn herum,
     * bei [smooth] werden die Normalen aus den Nachbarflächen gemittelt.
     */
    fun loft(
        rings: List<List<Vec3>>,
        material: Material,
        directions: List<Vec3> = emptyList(),
        ringNormals: List<List<Vec3>>? = null,
        smooth: Boolean = false,
    ): Solid {
        val points = rings.flatten()
        val center = points.mean()
        val sides = sideCorners(rings)
        val areas = ArrayList<Double>()
        val kept = ArrayList<List<RingCorner>>()
        val faces = ArrayList<Face>()
        sides.forEachIndexed { k, corners ->
            val p = corners.map { rings[it.ring][it.index] }
            var sum = Vec3.ZERO
            for (i in p.indices) sum += (p[i] - p[0]) cross (p[(i + 1) % p.size] - p[0])
            val area = sum.length
            if (area == 0.0) return@forEachIndexed
            var normal = sum.normalized()
            if ((normal dot (p.mean() - center)) < 0) normal = -normal
            faces += Face(p, normal, isCap = k >= sides.size - 2)
            areas += area
            kept += corners
        }
        val normals = if (smooth) averagedNormals(rings, faces, areas, kept) else ringNormals
        if (normals != null) {
            faces.forEachIndexed { k, f ->
                if (!f.isCap || smooth) f.cornerNormals = kept[k].map { normals[it.ring][it.index] }
            }
        }
        return add(Solid(faces, points, material, directions, isRound = normals != null))
    }

    private class RingCorner(val ring: Int, val index: Int)

    private fun sideCorners(rings: List<List<Vec3>>): List<List<RingCorner>> {
        val n = rings[0].size
        val out = ArrayList<List<RingCorner>>()
        for (r in 0 until rings.size - 1) {
            for (i in 0 until n) {
                val j = (i + 1) % n
                out += listOf(RingCorner(r, i), RingCorner(r, j), RingCorner(r + 1, j), RingCorner(r + 1, i))
            }
        }
        out += List(n) { RingCorner(0, it) }
        out += List(n) { RingCorner(rings.size - 1, it) }
        return out
    }

    private fun averagedNormals(rings: List<List<Vec3>>, faces: List<Face>, areas: List<Double>, corners: List<List<RingCorner>>): List<List<Vec3>> {
        val sums = rings.map { r -> Array(r.size) { Vec3.ZERO } }
        faces.forEachIndexed { k, f ->
            for (c in corners[k]) sums[c.ring][c.index] = sums[c.ring][c.index] + f.normal * areas[k]
        }
        return sums.map { r -> r.map { it.normalized() } }
    }

    fun box(x0: Double, y0: Double, z0: Double, x1: Double, y1: Double, z1: Double, material: Material): Solid {
        fun ring(z: Double) = listOf(Vec3(x0, y0, z), Vec3(x1, y0, z), Vec3(x1, y1, z), Vec3(x0, y1, z))
        val s = loft(listOf(ring(z0), ring(z1)), material, listOf(Vec3.X, Vec3.Y, Vec3.Z))
        s.bounds = Bounds(x0, y0, z0, x1, y1, z1)
        return s
    }

    /** Vierkantrohr mit Querschnitt [width] mal [height]. */
    fun tube(from: Vec3, to: Vec3, width: Double, material: Material = Material.STEEL, height: Double = width): Solid {
        val d = (to - from).normalized()
        val (u, w) = sideAxes(d)
        fun ring(p: Vec3) = SQUARE.map { (i, j) -> p + (u * (i * width / 2) + w * (j * height / 2)) }
        return loft(listOf(ring(from), ring(to)), material, listOf(d, u, w))
    }

    /** Zwei Richtungen senkrecht zu [d]. */
    fun sideAxes(d: Vec3): Pair<Vec3, Vec3> {
        val u = if (abs(d.z) > 0.99) Vec3.X else (d cross Vec3.Z).normalized()
        return u to (d cross u).normalized()
    }

    fun ring(center: Vec3, d: Vec3, radius: Double, corners: Int): List<Vec3> {
        val (u, w) = sideAxes(d)
        return List(corners) { i ->
            val t = (i + 0.5) / corners * 2 * Math.PI
            center + (u * (radius * cos(t)) + w * (radius * sin(t)))
        }
    }

    /** Rundstab, mit [endRadius] auch als Kegel. Ab zehn Ecken weich schattiert. */
    fun rod(
        from: Vec3,
        to: Vec3,
        radius: Double,
        material: Material = Material.STEEL,
        endRadius: Double = radius,
        corners: Int = 16,
    ): Solid {
        val d = (to - from).normalized()
        val normals = ring(Vec3.ZERO, d, 1.0, corners).takeIf { corners > 9 }
        val s = loft(
            listOf(ring(from, d, radius, corners), ring(to, d, endRadius, corners)),
            material,
            listOf(d),
            ringNormals = normals?.let { listOf(it, it) },
        )
        s.axis = Axis(from, to)
        return s
    }

    /** Dünne Stange zum Greifen. */
    fun grip(from: Vec3, to: Vec3, radius: Double, material: Material, corners: Int = 10): Solid =
        rod(from, to, radius, material, radius, corners).also { it.isGrip = true }

    /** Malt auf beide Enden eines Stabs Scheiben übereinander, die größte zuerst. */
    fun caps(rod: Solid, discs: List<Disc>, corners: Int = 20): Solid {
        val axis = checkNotNull(rod.axis)
        val d = axis.direction
        for ((center, normal) in listOf(axis.from to -d, axis.to to d)) {
            for (disc in discs) rod.paint(ring(center + normal * 0.002, d, disc.radius, corners), normal, disc.paint)
        }
        return rod
    }

    /** Polster mit runden Ecken und Fase. [u] und [v] sind halbe Kantenlängen, [thickness] geht durch das Polster. */
    fun pad(center: Vec3, u: Vec3, v: Vec3, thickness: Vec3, material: Material = Material.PAD, corner: Double = 0.08, bevel: Double = 0.035): Solid {
        val lu = u.length
        val lv = v.length
        val h = thickness.length
        val un = u.normalized()
        val vn = v.normalized()
        val wn = thickness.normalized()
        fun ring(height: Double, inset: Double) = PAD_CORNERS.flatMap { (su, sv, start) ->
            PAD_ANGLES.map { a ->
                val t = radians(a + start)
                center + wn * height + (un * (su * (lu - corner) + (corner - inset) * cos(t)) + vn * (sv * (lv - corner) + (corner - inset) * sin(t)))
            }
        }
        val s = loft(
            listOf(ring(-h / 2, bevel), ring(-h / 2 + bevel, 0.0), ring(h / 2 - bevel, 0.0), ring(h / 2, bevel)),
            material,
            listOf(un, vn, wn),
        )
        for (f in s.faces) {
            var a = f.normal dot un
            var b = f.normal dot vn
            if (abs(a) > abs(b)) b = 0.0 else a = 0.0
            f.shadingNormal = (un * a + vn * b + wn * (f.normal dot wn)).normalized()
        }
        return s
    }

    /** Zieht ein ebenes Vieleck um [way] in die Länge. */
    fun extrude(points: List<Vec3>, way: Vec3, material: Material): Solid =
        loft(listOf(points, points.map { it + way }), material, listOf(way.normalized(), (points[1] - points[0]).normalized()))

    /** Dünnes Blatt, von beiden Seiten sichtbar. */
    fun leaf(points: List<Vec3>, material: Material = Material.LEAF): Solid {
        val n = ((points[1] - points[0]) cross (points[2] - points[0])).normalized()
        val edges = points.mapIndexed { i, p -> (points[(i + 1) % points.size] - p).normalized() }
        return add(Solid(listOf(Face(points, n), Face(points, -n)), points, material, edges, isRound = false))
    }

    private class PadCorner(val u: Double, val v: Double, val angle: Double) {
        operator fun component1() = u
        operator fun component2() = v
        operator fun component3() = angle
    }

    private companion object {
        val SQUARE = listOf(1.0 to 1.0, 1.0 to -1.0, -1.0 to -1.0, -1.0 to 1.0)
        val PAD_CORNERS = listOf(PadCorner(1.0, 1.0, 0.0), PadCorner(-1.0, 1.0, 90.0), PadCorner(-1.0, -1.0, 180.0), PadCorner(1.0, -1.0, 270.0))
        val PAD_ANGLES = listOf(0.0, 30.0, 60.0, 90.0)
    }
}

internal class Disc(val radius: Double, val paint: Paint)
