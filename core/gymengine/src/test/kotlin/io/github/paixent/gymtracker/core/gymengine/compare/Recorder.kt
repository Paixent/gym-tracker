package io.github.paixent.gymtracker.core.gymengine.compare

import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Glow
import io.github.paixent.gymtracker.core.gymengine.render.Image
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import kotlin.math.abs

/** Zeichnet auf, was gemalt wird, in denselben Maßen wie src/test/js/recorder.mjs. */
internal class Recorder : Pen {
    /** [kind] wie in den Vergleichsdateien, dann alle Zahlen der Zeile. */
    class Op(val kind: Char, val color: Int, val numbers: DoubleArray)

    /** Farbstufen eines Verlaufs: Stelle, Rot, Grün, Blau, Deckkraft. */
    private fun stops(glow: Glow): DoubleArray = DoubleArray(glow.offsets.size * 5) {
        val i = it / 5
        val c = glow.colors[i]
        when (it % 5) {
            0 -> glow.offsets[i].toDouble()
            1 -> (c shr 16).toDouble()
            2 -> (c shr 8 and 255).toDouble()
            3 -> (c and 255).toDouble()
            else -> glow.alphas[i].toDouble()
        }
    }

    val ops = ArrayList<Op>()

    override fun fill(path: Contours, color: Int, alpha: Float) {
        ops += Op('f', color, doubleArrayOf(alpha.toDouble(), *measure(path)))
    }

    override fun stroke(path: Contours, color: Int, width: Float, alpha: Float, closed: Boolean) {
        ops += Op('s', color, doubleArrayOf(alpha.toDouble(), width.toDouble(), *measure(path).copyOf(4)))
    }

    override fun glow(glow: Glow) {
        glow.inside?.let(::beginClip)
        val at = doubleArrayOf(glow.centerX.toDouble(), glow.centerY.toDouble(), glow.radiusX.toDouble(), glow.radiusY.toDouble())
        ops += Op('g', 0, at + stops(glow))
        if (glow.inside != null) endClip()
    }

    override fun image(image: Image, left: Float, top: Float, width: Float, height: Float, alpha: Float) {
        ops += Op('i', 0, doubleArrayOf(alpha.toDouble(), left.toDouble(), top.toDouble(), width.toDouble(), height.toDouble()))
    }

    override fun beginClip(path: Contours) {
        ops += Op('c', 0, measure(path))
    }

    override fun endClip() {
        ops += Op('e', 0, DoubleArray(0))
    }

    /** Anzahl Umrisse, Anzahl Punkte, Mitte x, Mitte y, Fläche. */
    private fun measure(path: Contours): DoubleArray {
        var x = 0.0
        var y = 0.0
        var area = 0.0
        var start = 0
        for (c in 0 until path.contourCount) {
            val end = path.ends[c]
            var s = 0.0
            for (i in start until end) {
                val j = if (i + 1 < end) i + 1 else start
                x += path.xy[2 * i]
                y += path.xy[2 * i + 1]
                s += path.xy[2 * i].toDouble() * path.xy[2 * j + 1] - path.xy[2 * j].toDouble() * path.xy[2 * i + 1]
            }
            area += abs(s) / 2
            start = end
        }
        val n = path.pointCount.coerceAtLeast(1)
        return doubleArrayOf(path.contourCount.toDouble(), path.pointCount.toDouble(), x / n, y / n, area)
    }

    /** Dieselben Summen wie digest() in recorder.mjs. */
    fun digest(): DoubleArray {
        val s = DoubleArray(9)
        val list = ops.filter { it.kind == 'f' || it.kind == 's' }
        list.forEachIndexed { i, o ->
            val at = if (o.kind == 'f') 1 else 2
            val x = o.numbers[at + 2]
            val y = o.numbers[at + 3]
            val color = ((o.color shr 16) + 2 * (o.color shr 8 and 255) + 3 * (o.color and 255)).toDouble()
            val w = (i + 1.0) / list.size
            s[0] += 1.0
            s[1] += o.numbers[at + 1]
            s[2] += x
            s[3] += y
            s[4] += if (o.kind == 'f') o.numbers[at + 4] else 0.0
            s[5] += color
            s[6] += o.numbers[0]
            s[7] += w * (x + 2 * y)
            s[8] += w * color
        }
        return s
    }
}
