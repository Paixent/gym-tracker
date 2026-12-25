package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.geometry.COS30
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.solid.Chain
import io.github.paixent.gymtracker.core.gymengine.solid.MeshDecal
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import kotlin.math.min
import kotlin.math.sqrt

/** Ab diesem Lichtwert ist eine Fläche hell, ab [MID_FROM] mittel, darunter dunkel. */
internal const val LIGHT_FROM = 0.6
internal const val MID_FROM = -0.12

/**
 * Zeichnet bewegliche Teile: Umriss, dunkle Silhouette, darauf die mittlere und die helle Region, Lichtkante, Bemalung.
 * Die Tongrenzen laufen quer durch die Flächen und gleiten deshalb beim Drehen, statt von Fläche zu Fläche zu springen.
 * Ein Objekt gehört zu einem Thread, denn es hält Zwischenspeicher.
 */
internal class PartRenderer(var palette: Palette) {
    val order = PaintOrder()

    /** Öffnung der Tür. Teile mit [Part.isBehindDoor] erscheinen nur darin. */
    var doorway: Contours? = null

    private var scale = 33.0
    private var originX = 0.0
    private var originY = 0.0

    /** Bildpunkte je dp. */
    private var density = 1.0
    private var lineWidth = 0.9

    private val path = Contours()
    private val scratch = Point3()

    // Kantenzug je Fläche: next[Ecke] ist die nächste Ecke. Nummern ab vertexCount sind Schnittpunkte auf Kanten.
    private val next = IntArray(MAX_IDS) { -1 }
    private val used = IntArray(MAX_IDS)
    private val cutX = FloatArray(MAX_IDS)
    private val cutY = FloatArray(MAX_IDS)

    // Lichtrichtung in den Achsen des Teils
    private var lightU = 0.0
    private var lightW = 0.0
    private var lightD = 0.0

    fun prepare(scale: Double, originX: Double, originY: Double, density: Double) {
        if (scale != this.scale) order.forget()
        this.scale = scale
        this.originX = originX
        this.originY = originY
        this.density = density
        lineWidth = 0.9 * density
        order.density = density
    }

    fun prepare(view: Projection, density: Double) = prepare(view.scale, view.originX, view.originY, density)

    /** Rechnet Raum- und Bildschirmpunkte, sichtbare Flächen und den Umriss aus. Vor dem Zeichnen für jedes Teil nötig. */
    fun update(part: Part) {
        project(part)
        val visible = findVisibleFaces(part)
        moveAxes(part)
        part.outlineSize = if (visible) traceOutline(part) else 0
    }

    private fun project(part: Part) {
        val mesh = part.mesh
        val m = part.matrix
        val points = mesh.points
        val world = part.world
        val screenX = part.screenX
        val screenY = part.screenY
        val k = scale
        val kx = k * COS30
        val ox = originX
        val oy = originY
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m3 = m[3]; val m4 = m[4]; val m5 = m[5]
        val m6 = m[6]; val m7 = m[7]; val m8 = m[8]
        val m9 = m[9]; val m10 = m[10]; val m11 = m[11]
        var left = 1e9
        var right = -1e9
        var top = 1e9
        var bottom = -1e9
        var j = 0
        for (i in 0 until mesh.vertexCount) {
            val a = points[j].toDouble()
            val b = points[j + 1].toDouble()
            val c = points[j + 2].toDouble()
            val x = m0 * a + m3 * b + m6 * c + m9
            val y = m1 * a + m4 * b + m7 * c + m10
            val z = m2 * a + m5 * b + m8 * c + m11
            world[j] = x.toFloat()
            world[j + 1] = y.toFloat()
            world[j + 2] = z.toFloat()
            j += 3
            val u = (x - y) * kx + ox
            val v = ((x + y) * 0.5 - z) * k + oy
            screenX[i] = u.toFloat()
            screenY[i] = v.toFloat()
            if (u < left) left = u
            if (u > right) right = u
            if (v < top) top = v
            if (v > bottom) bottom = v
        }
        part.left = left.toFloat()
        part.top = top.toFloat()
        part.right = right.toFloat()
        part.bottom = bottom.toFloat()
    }

    private fun findVisibleFaces(part: Part): Boolean {
        val r = part.rotation
        val vx = r[0] + r[1] + r[2]
        val vy = r[3] + r[4] + r[5]
        val vz = r[6] + r[7] + r[8]
        val n = part.mesh.faceNormals
        val visible = part.isVisible
        var any = false
        var j = 0
        for (f in visible.indices) {
            val v = n[j] * vx + n[j + 1] * vy + n[j + 2] * vz > 1e-4
            visible[f] = v
            any = any || v
            j += 3
        }
        return any
    }

    private fun moveAxes(part: Part) {
        val mesh = part.mesh
        part.transform(mesh.centerX, mesh.centerY, mesh.centerZ, part.center)
        val axis = mesh.axis
        if (axis != null) {
            part.transform(axis[0], axis[1], axis[2], part.axisStart!!)
            part.transform(axis[3], axis[4], axis[5], part.axisEnd!!)
        }
        val r = part.rotation
        val d = mesh.directions
        for (i in part.directions.indices) {
            val a = d[3 * i]
            val b = d[3 * i + 1]
            val c = d[3 * i + 2]
            part.directions[i].set(
                r[0] * a + r[3] * b + r[6] * c,
                r[1] * a + r[4] * b + r[7] * c,
                r[2] * a + r[5] * b + r[8] * c,
            )
        }
    }

    /** Der Umriss besteht aus den Kanten zwischen sichtbaren und unsichtbaren Flächen. */
    private fun traceOutline(part: Part): Int {
        val mesh = part.mesh
        val visible = part.isVisible
        val starts = mesh.faceStart
        val corners = mesh.corners
        val neighbours = mesh.neighbours
        var n = 0
        for (f in visible.indices) {
            if (!visible[f]) continue
            val from = starts[f]
            val to = starts[f + 1]
            for (i in from until to) {
                val other = neighbours[i]
                if (other < 0 || !visible[other]) {
                    next[corners[i]] = corners[if (i + 1 < to) i + 1 else from]
                    used[n++] = corners[i]
                }
            }
        }
        if (n == 0) return 0
        val out = part.outline
        var size = 0
        var v = used[0]
        while (v >= 0 && size < n) {
            out[2 * size] = part.screenX[v]
            out[2 * size + 1] = part.screenY[v]
            size++
            v = next[v]
            if (v == used[0]) break
        }
        for (i in 0 until n) next[used[i]] = -1
        return size
    }

    /** Zeichnet [parts] in der richtigen Reihenfolge. Alle müssen vorher durch [update] gegangen sein. */
    fun draw(pen: Pen, parts: List<Part>) {
        val sorted = order.sort(parts)
        val n = order.count
        for (i in 0 until n) {
            val p = sorted[i]!!
            if (p.chain == Chain.NONE) {
                paint(pen, p, withOutline = true)
                continue
            }
            var first = -1
            for (j in 0 until i) {
                if (sorted[j]!!.chain == p.chain) {
                    first = j
                    break
                }
            }
            if (first < 0) {
                for (j in i until n) if (sorted[j]!!.chain == p.chain) paintOutline(pen, sorted[j]!!)
            } else if (isCovered(p, first + 1, i)) {
                paintOutline(pen, p)
            }
            paint(pen, p, withOutline = false)
        }
    }

    /** Liegt seit dem ersten Glied der Kette etwas Fremdes unter [p]? Dann braucht das Glied einen eigenen Umriss. */
    private fun isCovered(p: Part, from: Int, to: Int): Boolean {
        for (j in from until to) {
            val other = order.sorted[j]!!
            if (other.chain != p.chain && order.overlaps(other, p)) return true
        }
        return false
    }

    private fun paintOutline(pen: Pen, part: Part) {
        val door = doorway.takeIf { part.isBehindDoor }
        if (door != null) pen.beginClip(door)
        path.clear()
        addOutline(part, lineWidth / 2)
        pen.fill(path, palette.color(part.mesh.material, Palette.LINE, part.shadeRow))
        if (door != null) pen.endClip()
    }

    private fun paint(pen: Pen, part: Part, withOutline: Boolean) {
        val material = part.mesh.material
        val row = part.shadeRow
        val door = doorway.takeIf { part.isBehindDoor }
        if (door != null) pen.beginClip(door)
        if (withOutline) {
            path.clear()
            addOutline(part, lineWidth / 2)
            pen.fill(path, palette.color(material, Palette.LINE, row))
        }
        if (!withOutline || palette.hasLine(material)) {
            path.clear()
            // Glieder einer Kette etwas kleiner, sonst bleibt am Gelenk ein dunkler Saum
            addOutline(part, if (withOutline) 0.0 else -0.45 * density)
            pen.fill(path, palette.color(material, 2, row))
        }
        shine(part, Vec3.LIGHT)
        fillRegion(pen, part, MID_FROM, palette.color(material, 1, row))
        fillRegion(pen, part, LIGHT_FROM, palette.color(material, 0, row))
        val rim = palette.rim(material)
        if (rim != null && part.mesh.isRound) {
            shine(part, rim.direction)
            fillRegion(pen, part, rim.from, palette.color(material, Palette.RIM, row))
        }
        for (d in part.mesh.decals) paintDecal(pen, part, d)
        if (door != null) pen.endClip()
    }

    private fun fillRegion(pen: Pen, part: Part, from: Double, color: Int) {
        path.clear()
        addRegion(part, from)
        if (!path.isEmpty) pen.fill(path, color)
    }

    private fun shine(part: Part, light: Vec3) {
        val r = part.rotation
        val a = r[0] * light.x + r[1] * light.y + r[2] * light.z
        val b = r[3] * light.x + r[4] * light.y + r[5] * light.z
        val c = r[6] * light.x + r[7] * light.y + r[8] * light.z
        val normals = part.mesh.normals
        val out = part.light
        var j = 0
        for (i in out.indices) {
            out[i] = (normals[j] * a + normals[j + 1] * b + normals[j + 2] * c).toFloat()
            j += 3
        }
        lightU = a
        lightW = b
        lightD = c
    }

    /** Hängt an [path] an, wo der Lichtwert mindestens [from] ist. */
    private fun addRegion(part: Part, from: Double) {
        val mesh = part.mesh
        val visible = part.isVisible
        val starts = mesh.faceStart
        val corners = mesh.corners
        val neighbours = mesh.neighbours
        val screenX = part.screenX
        val screenY = part.screenY
        val light = part.light
        val shading = mesh.shadingNormals
        val firstCut = mesh.vertexCount
        var n = 0
        for (f in visible.indices) {
            if (!visible[f]) continue
            val start = starts[f]
            val end = starts[f + 1]
            if (mesh.isFlat[f]) {
                if (shading[3 * f] * lightU + shading[3 * f + 1] * lightW + shading[3 * f + 2] * lightD < from) continue
                for (i in start until end) path.point(screenX[corners[i]], screenY[corners[i]])
                path.endContour()
                continue
            }
            var leaving = -1
            var entering = -1
            for (i in start until end) {
                val a = corners[i]
                val b = corners[if (i + 1 < end) i + 1 else start]
                val va = light[a] - from
                val vb = light[b] - from
                val aIn = va >= 0
                val bIn = vb >= 0
                if (!aIn && !bIn) continue
                var segmentFrom = a
                var segmentTo = b
                if (aIn != bIn) {
                    val id = firstCut + mesh.edges[i]
                    val t = va / (va - vb)
                    cutX[id] = (screenX[a] + (screenX[b].toDouble() - screenX[a]) * t).toFloat()
                    cutY[id] = (screenY[a] + (screenY[b].toDouble() - screenY[a]) * t).toFloat()
                    if (aIn) {
                        segmentTo = id
                        leaving = id
                    } else {
                        segmentFrom = id
                        entering = id
                    }
                }
                val other = neighbours[i]
                if (other < 0 || !visible[other] || mesh.isFlat[other]) {
                    if (next[segmentFrom] < 0) used[n++] = segmentFrom
                    next[segmentFrom] = segmentTo
                }
            }
            if (leaving >= 0 && entering >= 0) {
                if (next[leaving] < 0) used[n++] = leaving
                next[leaving] = entering
            }
        }
        joinSegments(n, firstCut, screenX, screenY)
    }

    private fun joinSegments(n: Int, firstCut: Int, screenX: FloatArray, screenY: FloatArray) {
        for (i in 0 until n) {
            var v = used[i]
            if (next[v] < 0) continue
            var steps = 0
            while (v >= 0 && steps++ < 400) {
                if (v < firstCut) path.point(screenX[v], screenY[v]) else path.point(cutX[v], cutY[v])
                val w = next[v]
                next[v] = -1
                v = w
            }
            path.endContour()
        }
    }

    /** Hängt den Umriss an [path] an, um [width] Bildpunkte nach außen geschoben. */
    private fun addOutline(part: Part, width: Double) {
        val s = part.outline
        val n = part.outlineSize
        if (n < 3) return
        for (i in 0 until n) {
            val a = if (i > 0) i - 1 else n - 1
            val b = if (i + 1 < n) i + 1 else 0
            val x = s[2 * i].toDouble()
            val y = s[2 * i + 1].toDouble()
            var nx = y - s[2 * a + 1]
            var ny = s[2 * a] - x
            val mx = s[2 * b + 1] - y
            val my = x - s[2 * b]
            val l = sqrt(nx * nx + ny * ny).let { if (it == 0.0) 1.0 else it }
            val q = sqrt(mx * mx + my * my).let { if (it == 0.0) 1.0 else it }
            nx = nx / l + mx / q
            ny = ny / l + my / q
            val d = ((nx * nx + ny * ny) / 2).let { if (it == 0.0) 1.0 else it }
            val f = width * min(1.6, 1 / d)
            path.point((x + nx * f).toFloat(), (y + ny * f).toFloat())
        }
        path.endContour()
    }

    private fun paintDecal(pen: Pen, part: Part, decal: MeshDecal) {
        val r = part.rotation
        val nx = r[0] * decal.normalX + r[3] * decal.normalY + r[6] * decal.normalZ
        val ny = r[1] * decal.normalX + r[4] * decal.normalY + r[7] * decal.normalZ
        val nz = r[2] * decal.normalX + r[5] * decal.normalY + r[8] * decal.normalZ
        if (nx + ny + nz < 0.02) return
        val q = decal.points
        val kx = scale * COS30
        path.clear()
        var j = 0
        while (j < q.size) {
            val p = part.transform(q[j].toDouble(), q[j + 1].toDouble(), q[j + 2].toDouble(), scratch)
            path.point(((p.x - p.y) * kx + originX).toFloat(), (((p.x + p.y) * 0.5 - p.z) * scale + originY).toFloat())
            j += 3
        }
        path.endContour()
        val paint = decal.paint
        val color = if (paint.material == null) {
            paint.color
        } else {
            val tone = if (paint.tone != Paint.BY_LIGHT) paint.tone else toneOf(nx * Vec3.LIGHT.x + ny * Vec3.LIGHT.y + nz * Vec3.LIGHT.z)
            palette.color(paint.material, tone, part.shadeRow)
        }
        pen.fill(path, color, decal.alpha)
    }

    private companion object {
        const val MAX_IDS = 4096
    }
}

internal fun toneOf(light: Double): Int = if (light >= LIGHT_FROM) 0 else if (light >= MID_FROM) 1 else 2
