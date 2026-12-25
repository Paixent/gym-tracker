package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Rechteck in Feldern. */
internal class FloorArea(@JvmField val x0: Double, @JvmField val y0: Double, @JvmField val x1: Double, @JvmField val y1: Double)

/** Schatten auf einer waagrechten Fläche. Alle Teile werfen zusammen einen Umriss, damit Überlappungen nicht doppelt dunkel werden. */
internal class FloorShadow {
    /** Punktlicht, null für gleichmäßiges Licht von der Seite. */
    var lamp: Vec3? = null

    private val path = Contours()
    private var x = FloatArray(256)
    private var y = FloatArray(256)
    private val corners = IntArray(DIRECTIONS)

    /** Schatten von [parts] in der Höhe [height], abgeschnitten an [area]. Die Teile müssen auf dem neuesten Stand sein. */
    fun paint(pen: Pen, view: Projection, parts: List<Part>, alpha: Double, area: FloorArea, height: Double = 0.0) {
        path.clear()
        for (i in parts.indices) {
            val n = cast(parts[i], area, height)
            val m = findCorners(n)
            if (m < 3) continue
            for (c in 0 until m) {
                val px = x[corners[c]].toDouble()
                val py = y[corners[c]].toDouble()
                path.point(view.x(px, py).toFloat(), view.y(px, py, height).toFloat())
            }
            path.endContour()
        }
        if (!path.isEmpty) pen.fill(path, PURE_BLACK, alpha.toFloat())
    }

    private fun cast(part: Part, area: FloorArea, height: Double): Int {
        val world = part.world
        val n = world.size / 3
        if (n > x.size) {
            x = FloatArray(n * 2)
            y = FloatArray(n * 2)
        }
        val light = lamp
        for (i in 0 until n) {
            val px = world[3 * i].toDouble()
            val py = world[3 * i + 1].toDouble()
            val pz = world[3 * i + 2].toDouble()
            val h = max(0.0, pz - height)
            val sx: Double
            val sy: Double
            if (light != null) {
                val f = h / (light.z - pz)
                sx = px + (px - light.x) * f
                sy = py + (py - light.y) * f
            } else {
                sx = px - Vec3.LIGHT.x * h / Vec3.LIGHT.z
                sy = py - Vec3.LIGHT.y * h / Vec3.LIGHT.z
            }
            x[i] = clamp(sx, area.x0, area.x1).toFloat()
            y[i] = clamp(sy, area.y0, area.y1).toFloat()
        }
        return n
    }

    private fun clamp(v: Double, low: Double, high: Double) = if (v < low) low else if (v > high) high else v

    /** Die äußersten Punkte in ein paar Richtungen, für einen weichen Schatten genau genug. */
    private fun findCorners(n: Int): Int {
        var m = 0
        var last = -1
        for (d in 0 until DIRECTIONS) {
            val dx = COS[d].toDouble()
            val dy = SIN[d].toDouble()
            var farthest = -1e9
            var k = 0
            for (i in 0 until n) {
                val way = x[i] * dx + y[i] * dy
                if (way > farthest + 1e-7) {
                    farthest = way
                    k = i
                }
            }
            if (k != last && !(m > 0 && corners[0] == k)) {
                corners[m++] = k
                last = k
            }
        }
        return m
    }

    private companion object {
        const val DIRECTIONS = 14
        val COS = FloatArray(DIRECTIONS) { cos(it * PI / 7).toFloat() }
        val SIN = FloatArray(DIRECTIONS) { sin(it * PI / 7).toFloat() }
    }
}
