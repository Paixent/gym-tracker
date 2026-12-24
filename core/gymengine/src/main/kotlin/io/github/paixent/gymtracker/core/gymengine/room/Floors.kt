package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.box
import io.github.paixent.gymtracker.core.gymengine.geometry.insideOrNull
import io.github.paixent.gymtracker.core.gymengine.geometry.mapPoints
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.render.PURE_BLACK
import io.github.paixent.gymtracker.core.gymengine.render.PURE_WHITE
import io.github.paixent.gymtracker.core.gymengine.render.mixColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Bemalt den Boden. Die Reihenfolge der Zufallszahlen in [r] gehört zum Muster, nichts davon umstellen. */
internal class FloorPainter(
    private val brush: Brush,
    private val size: RoomSize,
    private val r: SeededRandom,
    private val isClean: Boolean,
    private val accent: Int,
) {
    private val width = size.width.toDouble()
    private val depth = size.depth.toDouble()
    private val area = width * depth

    private fun paint(p: Outline, color: Int, alpha: Double = 1.0) = brush(p, color, alpha)
    private fun rectangle(x0: Double, y0: Double, x1: Double, y1: Double, color: Int, alpha: Double = 1.0) = brush(box(x0, y0, x1, y1), color, alpha)
    private fun fillAll(color: Int) = rectangle(0.0, 0.0, width, depth, color)

    fun rubberTiles() {
        if (isClean) cleanRubber() else oldRubber()
    }

    private fun cleanRubber() {
        fillAll(0x38413C)
        for (x in 0 until size.width) {
            for (y in 0 until size.depth) if ((x + y) % 2 == 1) rectangle(x.toDouble(), y.toDouble(), x + 1.0, y + 1.0, 0x343C38)
        }
        repeat(size.width * size.depth * 8) {
            val x = 0.06 + r.next() * (width - 0.2)
            val y = 0.06 + r.next() * (depth - 0.2)
            speck(x, y, 0.02 + r.next() * 0.026, 0.7, if (it % 4 != 0) 0x4B5650 else mixColors(accent, PURE_WHITE, 0.1))
        }
        for (i in 1 until size.width) rectangle(i - 0.015, 0.0, i + 0.015, depth, 0x2A312D)
        for (i in 1 until size.depth) rectangle(0.0, i - 0.015, width, i + 0.015, 0x2A312D)
    }

    private fun oldRubber() {
        fillAll(0x171916)
        for (x in 0 until size.width) for (y in 0 until size.depth) oldRubberTile(x, y)
        repeat(size.width * size.depth * 13) {
            val x = 0.05 + r.next() * (width - 0.12)
            val y = 0.05 + r.next() * (depth - 0.12)
            val color = if (it % 9 == 0) mixColors(accent, 0x101410, 0.2) else if (it % 3 != 0) 0x5E6259 else 0x242622
            speck(x, y, 0.014 + r.next() * 0.022, 0.7, color)
        }
    }

    private fun oldRubberTile(x: Int, y: Int) {
        val k = r.next()
        val color = mixColors(0x434640, if (k < 0.5) PURE_BLACK else 0x74776E, abs(k - 0.5) * 0.22)
        val gap = 0.018
        val broken = if (r.next() < 0.09) 0.1 + r.next() * 0.1 else 0.0
        val tile = box(x + gap, y + gap, x + 1 - gap, y + 1 - gap)
        if (broken == 0.0) {
            paint(tile, color)
            return
        }
        paint(tile, 0x5E6056)
        paint(withBrokenCorner(tile, r.nextInt(4), broken), color)
    }

    /** Ersetzt Ecke [corner] durch eine kleine Bruchkante aus drei Punkten. */
    private fun withBrokenCorner(tile: Outline, corner: Int, size: Double): Outline {
        fun px(i: Int) = tile[2 * (i % 4)]
        fun py(i: Int) = tile[2 * (i % 4) + 1]
        val a = corner + 3
        val b = corner
        val d = corner + 1
        val inner = mix(mix(px(b), px(a), size * 0.4), mix(px(b), px(d), size * 0.5), 0.5) to
            mix(mix(py(b), py(a), size * 0.4), mix(py(b), py(d), size * 0.5), 0.5)
        val out = ArrayList<Double>()
        for (i in 0 until 4) {
            if (i != corner) {
                out += px(i)
                out += py(i)
                continue
            }
            out += mix(px(b), px(a), size)
            out += mix(py(b), py(a), size)
            out += inner.first
            out += inner.second
            out += mix(px(b), px(d), size * 0.8)
            out += mix(py(b), py(d), size * 0.8)
        }
        return out.toDoubleArray()
    }

    /** Kleines Dreieck, zum Beispiel ein Gummikorn. */
    private fun speck(x: Double, y: Double, s: Double, third: Double, color: Int, alpha: Double = 1.0) =
        paint(outline(x, y, x + s, y + s * 0.3, x + s * third, y + s), color, alpha)

    fun screed() {
        fillAll(if (isClean) 0xA9ADA8 else 0x575A50)
        repeat(times(area * 0.8)) {
            val patch = blob(r, r.next() * width, r.next() * depth, 0.4 + r.next() * 0.9, 0.3 + r.next() * 0.7, 13)
            val color = if (isClean) (if (r.next() < 0.5) 0xB4B8B3 else 0x9FA49F) else if (r.next() < 0.55) 0x42443B else 0x6F7265
            paint(patch, color, if (isClean) 0.35 else 0.28)
        }
        repeat(size.width * size.depth * 4) {
            val x = r.next() * width
            val y = r.next() * depth
            val s = 0.01 + r.next() * 0.025
            speck(x, y, s, 0.6, if (isClean) 0x8F948F else if (r.next() < 0.5) 0x33352D else 0x7E8173, 0.7)
        }
        val joint = if (isClean) 0x878C87 else 0x22241D
        for (i in 3 until size.width step 3) rectangle(i - 0.012, 0.0, i + 0.012, depth, joint)
        for (i in 3 until size.depth step 3) rectangle(0.0, i - 0.012, width, i + 0.012, joint)
        if (isClean) return
        val cracks = ArrayList<Outline>()
        repeat(times(area / 9)) { crack(r, r.next() * width, r.next() * depth, r.next() * 6.28, 1.1 + r.next() * 1.3, 0.026, cracks) }
        for (c in cracks) paint(c, 0x1E2019, 0.9)
        wornLine(0.55, 0.55, width - 0.5, 0.63)
        wornLine(0.55, 0.63, 0.63, depth - 0.5)
    }

    /** Abgetretene Markierung aus kurzen Stücken. */
    private fun wornLine(x0: Double, y0: Double, x1: Double, y1: Double) {
        val isAlongX = x1 - x0 > y1 - y0
        val n = Math.round((if (isAlongX) x1 - x0 else y1 - y0) / 0.22).toInt()
        val color = mixColors(accent, 0x8A8450, 0.25)
        for (i in 0 until n) {
            if (r.next() >= 0.72) continue
            val a = i / n.toDouble()
            val b = (i + 0.9 + r.next() * 0.1) / n
            if (isAlongX) {
                rectangle(x0 + (x1 - x0) * a, y0, x0 + (x1 - x0) * b, y1 - r.next() * 0.02, color, 0.55)
            } else {
                rectangle(x0, y0 + (y1 - y0) * a, x1 - r.next() * 0.02, y0 + (y1 - y0) * b, color, 0.55)
            }
        }
    }

    fun floorboards() {
        val board = 0.25
        fillAll(if (isClean) 0x8E6B3E else 0x1C150D)
        var row = 0
        while (row * board < depth) {
            var x = -r.next() * 1.6
            while (x < width) {
                val l = 1.5 + r.next() * 1.1
                val from = max(0.0, x) + 0.006
                val to = min(width, x + l) - 0.006
                if (to - from > 0.02) floorboard(from, row * board + 0.007, to, min(depth, (row + 1) * board) - 0.007)
                x += l
            }
            row++
        }
    }

    private fun floorboard(x0: Double, y0: Double, x1: Double, y1: Double) {
        val isLight = r.next() < 0.5
        val towards = if (isClean) (if (isLight) 0xD8B27E else 0xB08850) else if (isLight) 0x6C583D else 0x3A2D1D
        rectangle(x0, y0, x1, y1, mixColors(if (isClean) 0xC39A64 else 0x54432E, towards, r.next() * 0.8))
        repeat(3) {
            val u = x0 + r.next() * (x1 - x0) * 0.7
            val v = y0 + 0.03 + r.next() * 0.16
            val l = min(x1 - u, 0.2 + r.next() * 0.7)
            paint(outline(u, v, u + l * 0.5, v + 0.004, u + l, v, u + l * 0.5, v + 0.012), if (isClean) 0x9A7443 else 0x2A2015, 0.55)
        }
        if (!isClean && r.next() < 0.3) {
            val stain = blob(r, x0 + r.next() * (x1 - x0), y0 + 0.12, 0.1 + r.next() * 0.3, 0.05, 9, 0.4)
            paint(stain.mapPoints { u, v -> max(x0, min(x1, u)) to max(y0, min(y1, v)) }, if (r.next() < 0.5) 0x80694A else 0x201810, 0.4)
        }
        for (u in listOf(x0 + 0.05, x1 - 0.05)) rectangle(u - 0.008, y0 + 0.05, u + 0.008, y0 + 0.066, if (isClean) 0x7A5A30 else 0x12100B)
    }

    fun artificialTurf() {
        val green = if (isClean) mixColors(0x4E7A3C, accent, 0.4) else 0x33422A
        fillAll(green)
        for (x in 0 until size.width step 2) {
            rectangle(x.toDouble(), 0.0, min(width, x + 1.0), depth, if (isClean) mixColors(green, PURE_WHITE, 0.08) else 0x2B3823, 0.8)
        }
        repeat(size.width * size.depth * 26) {
            val x = r.next() * width
            val y = r.next() * depth
            val l = 0.03 + r.next() * 0.05
            val blade = outline(x, y, x + 0.012, y, x + 0.004 + l * 0.3, y - l)
                .mapPoints { a, b -> max(0.0, min(width, a)) to max(0.0, min(depth, b)) }
            paint(blade, if (r.next() < 0.5) mixColors(green, 0xC9D3A0, 0.22) else mixColors(green, PURE_BLACK, 0.3), 0.8)
        }
        if (!isClean) {
            repeat(times(area / 5)) {
                val patch = blob(r, r.next() * width, r.next() * depth, 0.2 + r.next() * 0.5, 0.15 + r.next() * 0.4, 13, 0.5)
                // die Farbe wird nur gezogen, wenn etwas zu sehen ist
                patch.insideOrNull(0.0, 0.0, width, depth)?.let { paint(it, if (r.next() < 0.5) 0x1D2416 else 0x4C4A34, 0.4) }
            }
        }
        val line = 0.06
        val white = if (isClean) 0xF1F1EC else 0xB5B5A4
        val edge = if (isClean) 0.95 else 0.5
        for (v in listOf(0.8, depth - 0.8 - line)) rectangle(0.8, v, width - 0.8, v + line, white, edge)
        for (v in listOf(0.8, width - 0.8 - line)) rectangle(v, 0.8, v + line, depth - 0.8, white, edge)
        rectangle(width / 2 - line / 2, 0.8, width / 2 + line / 2, depth - 0.8, white, if (isClean) 0.95 else 0.45)
    }

    fun treadPlate() {
        val line = if (isClean) 0x7F898D else 0x1B1D1A
        fillAll(if (isClean) 0xA7AFB2 else 0x4A4E49)
        for (x in 0 until size.width step 2) {
            for (y in 0 until size.depth step 2) {
                val k = r.next()
                val tone = if (k < 0.5) PURE_BLACK else PURE_WHITE
                rectangle(x.toDouble(), y.toDouble(), min(width, x + 2.0), min(depth, y + 2.0), tone, abs(k - 0.5) * 0.12)
            }
        }
        treadPattern()
        for (x in 0..size.width step 2) rectangle(max(0.0, x - 0.015), 0.0, min(width, x + 0.015), depth, line)
        for (y in 0..size.depth step 2) rectangle(0.0, max(0.0, y - 0.015), width, min(depth, y + 0.015), line)
        for (x in 0 until size.width step 2) {
            for (y in 0 until size.depth step 2) {
                for ((a, b) in RIVETS) if (x + a < width && y + b < depth) paint(disc(x + a, y + b, 0.035, 8, 0.785), line)
            }
        }
        if (isClean) return
        repeat(times(area / 2.5)) {
            val patch = blob(r, r.next() * width, r.next() * depth, 0.1 + r.next() * 0.4, 0.08 + r.next() * 0.3, 11, 0.5)
            if (patch.insideOrNull(0.0, 0.0, width, depth) != null) paint(patch, if (r.next() < 0.6) 0x5C351F else 0x14160F, 0.28)
        }
    }

    private fun treadPattern() {
        val s = 0.2
        val l = 0.062
        val w = 0.017
        for (i in 0 until times(width / s)) {
            for (j in 0 until times(depth / s)) {
                val x = (i + 0.5) * s
                val y = (j + 0.5) * s
                val f = if ((i + j) % 2 == 1) 1.0 else -1.0
                if (!isClean && r.next() < 0.06) continue
                val bump = outline(x - l, y - f * l, x - w, y + w * f, x + l, y + f * l, x + w, y - w * f)
                paint(bump, if (isClean) 0xCDD3D5 else 0x777B73, if (isClean) 0.9 else 0.4 + r.next() * 0.35)
            }
        }
    }

    private companion object {
        val RIVETS = listOf(0.14 to 0.14, 1.86 to 0.14, 0.14 to 1.86, 1.86 to 1.86)
    }
}
