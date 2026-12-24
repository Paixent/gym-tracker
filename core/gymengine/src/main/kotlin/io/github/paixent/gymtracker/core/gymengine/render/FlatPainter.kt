package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.clippedTo
import io.github.paixent.gymtracker.core.gymengine.geometry.convexHull
import io.github.paixent.gymtracker.core.gymengine.geometry.corners
import io.github.paixent.gymtracker.core.gymengine.geometry.grown
import io.github.paixent.gymtracker.core.gymengine.geometry.mean
import io.github.paixent.gymtracker.core.gymengine.geometry.orOne
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.geometry.reversedOutline
import io.github.paixent.gymtracker.core.gymengine.geometry.signedArea
import io.github.paixent.gymtracker.core.gymengine.geometry.simplified
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Rechnet feste Körper und Flächen einmal in Vielecke um, im Maßstab [ROOM_SCALE]. Langsam und gründlich, für alles, was sich nie bewegt.
 * Bewegliches zeichnet der [PartRenderer].
 */
internal class FlatPainter(private val materials: Materials) {
    private val projection = Projection(ROOM_SCALE)

    fun screenX(p: Vec3): Double = projection.x(p.x, p.y)
    fun screenY(p: Vec3): Double = projection.y(p.x, p.y, p.z)

    fun screen(points: List<Vec3>): Outline = outline(points.size) { screenX(points[it]) to screenY(points[it]) }

    fun polygon(target: Drawing, points: List<Vec3>, color: Int, alpha: Double = 1.0) = target.polygon(screen(points), color, alpha)

    /** Malt Körper von hinten nach vorne. */
    fun solids(target: Drawing, solids: List<Solid>) {
        for (s in SolidOrder(solids.map { SolidOrder.Item(it) }).sorted()) solid(target, s)
    }

    /** Umriss, dunkle Silhouette, mittlere und helle Region, Lichtkante, Bemalung. */
    fun solid(target: Drawing, s: Solid) {
        val shades = materials[s.material]
        val brightness = s.brightness ?: 1.0
        val hull = convexHull(screen(s.points)).simplified(0.04)
        target.polygon(hull.grown(LINE_WIDTH / 2), dimmed(if (shades.line >= 0) shades.line else shades.dark, brightness))
        if (shades.line >= 0) target.polygon(hull, dimmed(shades.dark, brightness))

        val faces = visibleFaces(s)
        fun region(light: Vec3, from: Double, color: Int) {
            val loops = ToneRegion(from).outlines(faces, light)
            if (loops.isNotEmpty()) target.polygons(loops, dimmed(color, brightness))
        }
        region(Vec3.LIGHT, MID_FROM, shades.mid)
        region(Vec3.LIGHT, LIGHT_FROM, shades.light)
        val rim = shades.rim
        if (rim != null && s.isRound) region(rim.direction, rim.from, rim.color)
        for (d in s.decals) {
            if ((d.normal dot Vec3.VIEWER) > 0.01) polygon(target, d.points, colorOf(d.paint, d.normal, brightness), d.alpha)
        }
    }

    private fun visibleFaces(s: Solid): List<ToneRegion.VisibleFace> {
        val out = ArrayList<ToneRegion.VisibleFace>()
        for (f in s.faces) {
            if ((f.normal dot Vec3.VIEWER) <= 1e-4) continue
            val points = screen(f.points)
            val area = points.signedArea()
            if (abs(area) < 1e-6) continue
            val normal = f.shadingNormal ?: f.normal
            out += if (area < 0) {
                ToneRegion.VisibleFace(points.reversedOutline(), normal, f.cornerNormals?.reversed())
            } else {
                ToneRegion.VisibleFace(points, normal, f.cornerNormals)
            }
        }
        return out
    }

    private fun colorOf(paint: Paint, normal: Vec3, brightness: Double): Int {
        if (paint.material == null) return dimmed(paint.color, brightness)
        val tone = if (paint.tone != Paint.BY_LIGHT) paint.tone else toneOf(normal dot Vec3.LIGHT)
        return dimmed(materials[paint.material].tone(tone), brightness)
    }

    /** Schatten auf dem Boden eines Raums, alle Umrisse zusammen, damit Überlappungen nicht doppelt dunkel werden. */
    fun shadow(target: Drawing, solids: List<Solid>, alpha: Double, roomWidth: Double, roomDepth: Double) {
        val outlines = ArrayList<Outline>()
        for (s in solids) {
            val onFloor = outline(s.points.size) {
                val p = s.points[it]
                val h = max(0.0, p.z)
                p.x - Vec3.LIGHT.x * h / Vec3.LIGHT.z to p.y - Vec3.LIGHT.y * h / Vec3.LIGHT.z
            }
            val clipped = convexHull(onFloor).clippedTo(0.0, 0.0, roomWidth, roomDepth)
            if (clipped.corners < 3) continue
            var q = outline(clipped.corners) {
                val x = clipped[2 * it]
                val y = clipped[2 * it + 1]
                projection.x(x, y) to projection.y(x, y, 0.0)
            }.simplified(0.15)
            if (q.signedArea() < 0) q = q.reversedOutline()
            if (q.signedArea() > 0.5) outlines += q
        }
        if (outlines.isNotEmpty()) target.polygons(outlines, PURE_BLACK, alpha)
    }

    companion object {
        /** Bildpunkte je Feld, in denen Räume gerechnet werden. Feine Details unter einem Zehntel davon fallen weg. */
        const val ROOM_SCALE = 33.2
        private const val LINE_WIDTH = 0.9
    }
}

/** Sucht den Umriss aller Stellen, die mindestens [from] hell sind. */
private class ToneRegion(private val from: Double) {
    class VisibleFace(val points: Outline, val normal: Vec3, val cornerNormals: List<Vec3>?)

    private class Edge(val x: Double, val y: Double, val start: Int, val end: Int)

    private val ids = HashMap<Long, Int>()
    private val edges = LinkedHashMap<Long, Edge>()

    fun outlines(faces: List<VisibleFace>, light: Vec3): List<Outline> {
        for (f in faces) addFace(f, light)
        // offene Kanten je Startpunkt. Die Reihenfolge entscheidet an Berührpunkten, deshalb überall einfügungstreu
        val open = LinkedHashMap<Int, ArrayList<Edge>>()
        for (e in edges.values) open.getOrPut(e.start) { ArrayList() } += e
        val loops = ArrayList<Outline>()
        for ((start, list) in open) {
            while (list.isNotEmpty()) {
                val loop = walk(open, start)
                if (loop.corners > 2 && abs(loop.signedArea()) > 0.25) loops += loop.simplified(0.06)
            }
        }
        return loops
    }

    private fun walk(open: Map<Int, ArrayList<Edge>>, start: Int): Outline {
        val found = ArrayList<Edge>()
        var at = start
        while (found.size < 2000) {
            val e = open[at]?.removeLastOrNull() ?: break
            found += e
            at = e.end
            if (at == start) break
        }
        return outline(found.size) { found[it].x to found[it].y }
    }

    private fun addFace(face: VisibleFace, light: Vec3) {
        val normals = face.cornerNormals
        val points = if (normals == null) {
            if ((face.normal dot light) < from) return
            face.points
        } else {
            brightPart(face.points, DoubleArray(normals.size) { (normals[it] dot light) - from })
        }
        val n = points.corners
        if (n < 3) return
        val corner = IntArray(n) { vertex(points[2 * it], points[2 * it + 1]) }
        for (i in 0 until n) {
            val a = corner[i]
            val b = corner[(i + 1) % n]
            if (a == b) continue
            // dieselbe Kante in Gegenrichtung liegt im Inneren
            if (edges.remove(b.toLong() shl 32 or a.toLong()) == null) {
                edges[a.toLong() shl 32 or b.toLong()] = Edge(points[2 * i], points[2 * i + 1], a, b)
            }
        }
    }

    /** Schneidet die Fläche entlang der Linie ab, an der [above] null wird. */
    private fun brightPart(p: Outline, above: DoubleArray): Outline {
        val out = ArrayList<Double>()
        val n = p.corners
        for (i in 0 until n) {
            val j = (i + 1) % n
            val a = above[i]
            val b = above[j]
            if (a >= 0) {
                out += p[2 * i]
                out += p[2 * i + 1]
            }
            if (a >= 0 != b >= 0) {
                val t = a / (a - b)
                out += p[2 * i] + (p[2 * j] - p[2 * i]) * t
                out += p[2 * i + 1] + (p[2 * j + 1] - p[2 * i + 1]) * t
            }
        }
        return out.toDoubleArray()
    }

    private fun vertex(x: Double, y: Double): Int =
        ids.getOrPut(Math.round(x * 50) shl 32 or (Math.round(y * 50) and 0xFFFFFFFF)) { ids.size }
}

/** Reihenfolge fester Körper von hinten nach vorne, über trennende Ebenen. */
private class SolidOrder(private val items: List<Item>) {
    class Item(val solid: Solid) {
        /** Umriss bei einem Bildpunkt je Feld. */
        val hull: Outline = convexHull(outline(solid.points.size) { val p = solid.points[it]; UNIT.x(p.x, p.y) to UNIT.y(p.x, p.y, p.z) })
        val depth = solid.points.mean() dot Vec3.VIEWER
        val axes: List<Vec3> by lazy {
            val limit = if (solid.isRound) 0.94 else 0.999
            val out = ArrayList<Vec3>()
            for (f in solid.faces) if (out.none { abs(it dot f.normal) > limit }) out += f.normal
            out
        }
    }

    fun sorted(): List<Solid> {
        val n = items.size
        val after = List(n) { ArrayList<Int>() }
        val blockers = IntArray(n)
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (isSeparated(items[i].hull, items[j].hull) || isSeparated(items[j].hull, items[i].hull)) continue
                val f = compare(items[i], items[j])
                if (f > 0) {
                    after[j] += i
                    blockers[i]++
                } else if (f < 0) {
                    after[i] += j
                    blockers[j]++
                }
            }
        }
        val left = (0 until n).toMutableList()
        val out = ArrayList<Solid>(n)
        while (left.isNotEmpty()) {
            val free = left.filter { blockers[it] == 0 }
            val pick = free.ifEmpty { left }.minBy { items[it].depth }
            left.remove(pick)
            out += items[pick].solid
            for (k in after[pick]) blockers[k]--
        }
        return out
    }

    /** Liegt [q] ganz auf der Außenseite einer Kante von [p]? */
    private fun isSeparated(p: Outline, q: Outline): Boolean {
        for (i in 0 until p.corners) {
            val j = (i + 1) % p.corners
            val nx = p[2 * j + 1] - p[2 * i + 1]
            val ny = p[2 * i] - p[2 * j]
            val l = sqrt(nx * nx + ny * ny).orOne()
            var far = -1e9
            for (k in 0 until p.corners) far = max(far, (p[2 * k] * nx + p[2 * k + 1] * ny) / l)
            var near = 1e9
            for (k in 0 until q.corners) near = minOf(near, (q[2 * k] * nx + q[2 * k + 1] * ny) / l)
            if (near >= far - 0.004) return true
        }
        return false
    }

    /** Über 0: [a] liegt vor [b]. */
    private fun compare(a: Item, b: Item): Int {
        val axes = ArrayList<Vec3>(a.axes)
        axes += b.axes
        for (d in a.solid.directions) {
            for (e in b.solid.directions) {
                val c = d cross e
                if (c.length > 0.05) axes += c.normalized()
            }
        }
        var best = -1e9
        var side = 0
        for (axis in axes) {
            val k = axis dot Vec3.VIEWER
            if (abs(k) < 0.02) continue
            val n = if (k < 0) -axis else axis
            val pa = a.solid.points.map { it dot n }
            val pb = b.solid.points.map { it dot n }
            val aInFront = pa.min() - pb.max()
            val bInFront = pb.min() - pa.max()
            if (aInFront > best) {
                best = aInFront
                side = 1
            }
            if (bInFront > best) {
                best = bInFront
                side = -1
            }
        }
        return side
    }

    private companion object {
        val UNIT = Projection()
    }
}
