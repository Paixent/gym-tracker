package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.geometry.COS30
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Aus dem undichten Rohr fällt alle paar Sekunden ein Tropfen in den Eimer und macht dort Ringe. */
internal class Drip {
    private val path = Contours()

    /** Sekunden bis zum nächsten Tropfen, 0 solange sich etwas bewegt. */
    fun wait(seconds: Double): Double = (seconds % EVERY).let { if (it < GROW + FALL + RING) 0.0 else EVERY - it }

    /** Der Eimer steht bei [y] an der linken Wand. [seconds] ist die laufende Zeit, [STILL] ein ruhiges Bild. */
    fun paint(pen: Pen, view: Projection, density: Double, y: Double, seconds: Double) {
        val k = view.scale
        val x = view.x(BUCKET_X, y)
        val floor = view.y(BUCKET_X, y, 0.0)
        val t = if (seconds < 0) 0.5 * GROW else seconds % EVERY
        drop(pen, x, floor - (TOP - 0.02) * k, if (t < GROW) 0.35 + 0.65 * (t / GROW) else 0.35, k, density)
        if (t >= GROW && t < GROW + FALL) {
            val u = (t - GROW) / FALL
            drop(pen, x, floor - (TOP - (TOP - WATER) * u * u) * k, 1.0, k, density)
        }
        val w = (t - GROW - FALL) / RING
        if (w > 0 && w < 1) splash(pen, x + 0.08 * k * COS30, floor, w, k)
    }

    private fun drop(pen: Pen, x: Double, y: Double, size: Double, k: Double, density: Double) {
        val r = 0.044 * size * k
        shape(x, y, r, 0.35 * density)
        pen.fill(path, EDGE)
        shape(x, y, r, 0.0)
        pen.fill(path, LIGHT)
    }

    /** Unten rund, oben spitz, um [edge] Bildpunkte dicker. */
    private fun shape(x: Double, y: Double, r: Double, edge: Double) {
        path.clear()
        for (i in ARC_COS.indices) path.point((x + (r + edge) * ARC_COS[i]).toFloat(), (y + (r + edge) * ARC_SIN[i]).toFloat())
        path.point(x.toFloat(), (y - 2.6 * r - edge).toFloat())
        path.endContour()
    }

    private fun splash(pen: Pen, x: Double, floor: Double, w: Double, k: Double) {
        val alpha = (0.8 * (1 - w)).toFloat()
        val r = (0.03 + 0.09 * w) * k
        path.clear()
        path.ellipse(x.toFloat(), (floor - (WATER - 0.04) * k).toFloat(), (r * 1.2247).toFloat(), (r * 0.7071).toFloat())
        pen.stroke(path, LIGHT, (0.02 * k).toFloat(), alpha, closed = true)
        val height = floor - (WATER + 0.5 * w - 0.62 * w * w) * k
        val radius = (0.018 * k).toFloat()
        for (side in -1..1 step 2) {
            path.clear()
            path.ellipse((x + side * (0.05 + 0.16 * w) * k).toFloat(), height.toFloat(), radius, radius)
            pen.fill(path, LIGHT, alpha)
        }
    }

    companion object {
        const val STILL = -1.0
        private const val EVERY = 3.2
        private const val GROW = 0.7
        private const val FALL = 0.62
        private const val RING = 0.45
        private const val BUCKET_X = 0.14

        /** Höhe der undichten Stelle und des Wassers im Eimer. */
        private const val TOP = 2.71
        private const val WATER = 0.24
        private const val EDGE = 0x16211F
        private const val LIGHT = 0xA9C6C2
        private const val ARC = 16
        private val ARC_COS = DoubleArray(ARC) { cos(-0.5 + (PI + 1) * it / (ARC - 1)) }
        private val ARC_SIN = DoubleArray(ARC) { sin(-0.5 + (PI + 1) * it / (ARC - 1)) }
    }
}
