package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.box
import io.github.paixent.gymtracker.core.gymengine.geometry.clippedTo
import io.github.paixent.gymtracker.core.gymengine.geometry.corners
import io.github.paixent.gymtracker.core.gymengine.geometry.insideOrNull
import io.github.paixent.gymtracker.core.gymengine.geometry.mapPoints
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.geometry.signedArea
import io.github.paixent.gymtracker.core.gymengine.render.PURE_BLACK
import io.github.paixent.gymtracker.core.gymengine.render.PURE_WHITE
import io.github.paixent.gymtracker.core.gymengine.render.accentFill
import io.github.paixent.gymtracker.core.gymengine.render.accentLine
import io.github.paixent.gymtracker.core.gymengine.render.mixColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Bemalt eine Wand der Länge [length]. x läuft entlang der Wand, y nach oben.
 * Die Reihenfolge der Zufallszahlen in [r] gehört zum Muster, nichts davon umstellen.
 */
internal class WallPainter(
    private val brush: Brush,
    private val length: Double,
    private val r: SeededRandom,
    private val isClean: Boolean,
    private val accent: Int,
    private val isRight: Boolean,
) {
    private fun paint(p: Outline, color: Int, alpha: Double = 1.0) = brush(p, color, alpha)
    private fun rectangle(x0: Double, y0: Double, x1: Double, y1: Double, color: Int, alpha: Double = 1.0) = brush(box(x0, y0, x1, y1), color, alpha)

    /** Sichtbeton aus geschalten Platten mit Ankerlöchern. */
    fun concrete() {
        val columns = max(3, Math.round(length / 1.6).toInt())
        val w = length / columns
        val h = WALL_HEIGHT / 3
        val light = if (isClean) 0xCDD1CC else 0x83857A
        val dark = if (isClean) 0x9CA29D else 0x22241E
        rectangle(0.0, 0.0, length, WALL_HEIGHT, if (isClean) 0xB4B9B4 else 0x6E7164)
        for (i in 0 until columns) {
            for (j in 0 until 3) {
                val k = (r.next() - 0.5) * 0.16
                val x0 = i * w
                val y0 = j * h
                rectangle(x0, y0, x0 + w, y0 + h, if (k > 0) light else dark, abs(k) * (if (isClean) 2.0 else 1.6))
                if (!isClean) boardMarks(x0, y0, w, h)
            }
        }
        concreteJoints(columns, w, h)
        for (i in 0 until columns) {
            for (j in 0 until 3) {
                for ((u, v) in ANCHOR_HOLES) anchorHole((i + u) * w, (j + v) * h, light)
            }
        }
        if (isClean) return
        repeat(times(length * 1.1)) {
            val stain = blob(r, r.next() * length, 0.4 + r.next() * 2.4, 0.3 + r.next() * 0.5, 0.2 + r.next() * 0.4, 11)
            paint(stain, if (r.next() < 0.6) 0x1E201A else 0x83857A, 0.13)
        }
        val cracks = ArrayList<Outline>()
        repeat(times(length / 2.6)) {
            crack(r, 0.8 + it * 2.6 + r.next(), 0.9 + r.next() * 1.2, if (r.next() < 0.5) -1.2 else 1.9, 1.2, 0.027, cracks)
        }
        for (c in cracks) paint(c, 0x12140F, 0.9)
    }

    /** Abdrücke der Schalbretter und kleine Fehlstellen. */
    private fun boardMarks(x0: Double, y0: Double, w: Double, h: Double) {
        for (g in 1 until 5) {
            val y = y0 + g * h / 5 + (r.next() - 0.5) * 0.02
            paint(outline(x0, y, x0 + w, y + (r.next() - 0.5) * 0.012, x0 + w, y + 0.012, x0, y + 0.012), 0x2C2E28, 0.3 + r.next() * 0.2)
        }
        repeat(5) {
            val y = y0 + r.next() * h
            val x = x0 + r.next() * w * 0.8
            val l = 0.1 + r.next() * 0.35
            val mark = outline(x, y, x + l, y + 0.004, x + l * 0.9, y + 0.016, x + 0.02, y + 0.013)
            paint(mark, if (r.next() < 0.5) 0x7A7C70 else 0x34362E, 0.5)
        }
    }

    private fun concreteJoints(columns: Int, w: Double, h: Double) {
        val line = if (isClean) 0x858B86 else 0x1D1F1A
        val edge = if (isClean) 0xD9DCD8 else 0x7E8074
        for (i in 1 until columns) {
            rectangle(i * w - 0.014, 0.0, i * w + 0.014, WALL_HEIGHT, line)
            rectangle(i * w + 0.014, 0.0, i * w + 0.026, WALL_HEIGHT, edge, 0.4)
        }
        for (j in 1 until 3) {
            rectangle(0.0, j * h - 0.013, length, j * h + 0.013, line)
            rectangle(0.0, j * h - 0.026, length, j * h - 0.013, edge, 0.35)
        }
    }

    private fun anchorHole(x: Double, y: Double, light: Int) {
        paint(disc(x, y, 0.045, 9, 0.698), light, 0.5)
        paint(disc(x, y, 0.03, 9, 0.698), if (isClean) 0x7B817C else 0x141612)
        if (!isClean && r.next() < 0.45) {
            val l = 0.2 + r.next() * 0.6
            val run = outline(x - 0.018, y - 0.02, x + 0.018, y - 0.02, x + 0.008, y - l * 0.7, x, y - l, x - 0.01, y - l * 0.6)
            paint(run, if (r.next() < 0.35) 0x4E3521 else 0x20261A, 0.45)
        }
    }

    /** Alte Ziegel. [marks] sind Schriftzüge, die beim Malen auf jedem Stein anders verwittern. */
    fun bricks(marks: List<PaintMark>) {
        rectangle(0.0, 0.0, length, WALL_HEIGHT, if (isClean) 0xB9B7AE else 0x262420)
        val tones = if (isClean) CLEAN_BRICKS else if (isRight) RIGHT_BRICKS else LEFT_BRICKS
        for (j in 0 until times(WALL_HEIGHT / BRICK_H)) {
            for (i in -1 until times(length / BRICK_W)) {
                val shift = j % 2 * BRICK_W / 2
                val x0 = max(0.0, i * BRICK_W + shift + JOINT / 2)
                val x1 = min(length, (i + 1) * BRICK_W + shift - JOINT / 2)
                val y0 = j * BRICK_H + JOINT / 2
                val y1 = min(WALL_HEIGHT, (j + 1) * BRICK_H - JOINT / 2)
                if (x1 - x0 < 0.03 || y1 - y0 < 0.02) continue
                val gap = r.next()
                val tone = tones[r.nextInt(tones.size)]
                if (isClean) rectangle(x0, y0, x1, y1, tone) else oldBrick(x0, y0, x1, y1, tone, isMissing = gap < 0.012 && y0 < 1.1, marks)
            }
        }
        if (isClean) return
        repeat(times(length * 1.2)) {
            val stain = blob(r, r.next() * length, 0.3 + r.next() * 2.6, 0.35 + r.next() * 0.6, 0.2 + r.next() * 0.4, 11)
            paint(stain, if (r.next() < 0.7) 0x0E0D09 else 0x857A62, 0.12)
        }
    }

    private fun oldBrick(x0: Double, y0: Double, x1: Double, y1: Double, tone: Int, isMissing: Boolean, marks: List<PaintMark>) {
        val color = mixColors(tone, PURE_BLACK, r.next() * 0.18)
        if (isMissing) {
            rectangle(x0, y0, x1, y1, 0x100E0B)
            return
        }
        val cut = if (r.next() < 0.13) 0.03 + r.next() * 0.05 else 0.0
        if (cut > 0) paint(outline(x0, y0, x1 - cut, y0, x1, y0 + cut * 0.8, x1, y1, x0, y1), color) else rectangle(x0, y0, x1, y1, color)
        rectangle(x0, y1 - 0.018, x1, y1, mixColors(color, 0xC4B496, 0.22), 0.7)
        val w = x1 - x0
        if (r.next() < 0.25) {
            val u = x0 + r.next() * w * 0.6
            val v = y0 + r.next() * 0.07
            val chip = outline(u, v, u + 0.07, v + 0.01, u + 0.06, v + 0.04, u + 0.01, v + 0.03)
            paint(chip, if (r.next() < 0.5) 0x27201A else 0x6A5A4A, 0.7)
        }
        for (m in marks) {
            val p = m.shape.clippedTo(x0, y0, x1, y1)
            if (p.corners < 3 || abs(p.signedArea()) < 4e-4) continue
            val f = r.next()
            if (f < m.missing) continue
            val base = if (m.isLettering) accentLine(accent) else accent
            paint(p, mixColors(base, if (f < 0.5) 0xDCDCCB else 0x10140C, m.wear * (if (f < 0.5) 0.7 else 0.6) * r.next()), 0.94)
            if (f > 0.68) {
                val u = x0 + r.next() * w * 0.7
                val v = y0 + r.next() * 0.08
                val l = 0.04 + r.next() * 0.09
                val scratch = outline(u, v, u + l, v + 0.012, u + l * 0.8, v + 0.045, u + l * 0.2, v + 0.03)
                scratch.insideOrNull(x0, y0, x1, y1)?.let { paint(it, color) }
            }
        }
    }

    /** Putz mit einem Anstrich aus alter Ölfarbe bis auf Schulterhöhe. */
    fun oilPaint() {
        val z = 1.36
        rectangle(0.0, 0.0, length, WALL_HEIGHT, if (isClean) 0xE4E4DD else 0x77786A)
        rectangle(0.0, 0.0, length, z, if (isClean) accent else mixColors(accentFill(accent), accent, 0.35))
        rectangle(0.0, z, length, z + 0.05, if (isClean) mixColors(accent, PURE_BLACK, 0.3) else 0x14170F)
        if (isClean) {
            rectangle(0.0, z - 0.12, length, z - 0.07, mixColors(accent, PURE_WHITE, 0.45))
            return
        }
        repeat(times(length * 2.2)) {
            val stain = blob(r, r.next() * length, z + 0.2 + r.next() * 1.5, 0.3 + r.next() * 0.5, 0.2 + r.next() * 0.35, 11)
            paint(stain, if (r.next() < 0.6) 0x3B3D33 else 0x93947F, 0.16)
        }
        repeat(times(length * 3)) {
            val x = r.next() * length
            val l = 0.2 + r.next() * 0.5
            val shine = outline(x, 0.1 + r.next() * 1.1, x + l, 0.12 + r.next() * 1.1, x + l * 0.9, 0.2 + r.next() * 1.1)
            paint(shine, mixColors(accent, BONE, 0.3), 0.1)
        }
        repeat(times(length * 1.5)) { peeledSpot(z) }
        rectangle(0.0, z - 0.02, length, z, mixColors(accent, BONE, 0.35), 0.5)
        val cracks = ArrayList<Outline>()
        repeat(times(length / 2.4)) { crack(r, 0.5 + it * 2.4 + r.next(), 2.7, -1.4, 1.3, 0.022, cracks) }
        for (c in cracks) paint(c, 0x2A2B22, 0.9)
    }

    private fun peeledSpot(top: Double) {
        val x = r.next() * length
        val y = 0.1 + r.next() * (top - 0.2)
        val s = 0.05 + r.next() * r.next() * 0.26
        val b = blob(r, x, y, s, s * 0.7, 10, 0.5)
        paint(b.mapPoints { a, d -> a + 0.012 to min(top, d + 0.014) }, mixColors(accent, BONE, 0.4), 0.8)
        paint(b.mapPoints { a, d -> a to min(top, d) }, 0x7C7D6D)
        if (s > 0.16) paint(blob(r, x, y, s * 0.5, s * 0.32, 8, 0.5), 0x5B4A3A)
    }

    /** Alte Fliesen bis über Kopfhöhe, sauber bis zur Decke. */
    fun tiles() {
        val w = if (isClean) 0.4 else 0.26
        val h = if (isClean) 0.2 else 0.26
        val top = if (isClean) WALL_HEIGHT else 2.21
        val gap = 0.01
        rectangle(0.0, 0.0, length, WALL_HEIGHT, if (isClean) 0xCFCFC9 else 0x5B5D52)
        if (!isClean) {
            repeat(times(length * 1.4)) {
                val stain = blob(r, r.next() * length, 2.3 + r.next() * 0.8, 0.3 + r.next() * 0.4, 0.2 + r.next() * 0.3, 11)
                paint(stain, if (r.next() < 0.6) 0x2A2C24 else 0x7B7D6E, 0.2)
            }
            rectangle(0.0, 0.0, length, top, 0x23251D)
        }
        for (j in 0 until times(top / h)) {
            for (i in -1 until times(length / w)) {
                val shift = if (isClean && j % 2 == 1) w / 2 else 0.0
                val x0 = max(0.0, i * w + shift + gap)
                val x1 = min(length, (i + 1) * w + shift - gap)
                val y0 = j * h + gap
                val y1 = min(top, (j + 1) * h - gap)
                if (x1 - x0 < 0.03 || y1 - y0 < 0.02) continue
                val f = r.next()
                if (isClean) {
                    rectangle(x0, y0, x1, y1, if (j == 7) accent else if (f < 0.5) 0xF3F3EE else 0xECECE6)
                } else {
                    oldTile(x0, y0, x1, y1, f, isAccentRow = j == 6)
                }
            }
        }
        if (isClean) return
        repeat(times(length * 2)) {
            val x = r.next() * length
            val l = 0.3 + r.next() * 1.1
            val v = 0.03 + r.next() * 0.04
            paint(outline(x - v, top, x + v, top, x + v * 0.4, top - l * 0.7, x, top - l, x - v * 0.6, top - l * 0.6), 0x3E4A26, 0.3)
        }
    }

    private fun oldTile(x0: Double, y0: Double, x1: Double, y1: Double, f: Double, isAccentRow: Boolean) {
        if (f < 0.045) {
            rectangle(x0, y0, x1, y1, if (f < 0.02) 0x3A3B31 else 0x565749)
            return
        }
        val color = if (isAccentRow) {
            mixColors(accentFill(accent), accent, 0.5 * r.next() + 0.3)
        } else {
            mixColors(0xA3A394, if (f < 0.5) 0x5C6048 else 0xB9B9A8, r.next() * 0.45)
        }
        rectangle(x0, y0, x1, y1, color)
        paint(outline(x0, y1 - 0.03, x0, y1, x1, y1, x1, y1 - 0.015), 0xD3D3C2, 0.28)
        if (f > 0.93) {
            val a = x0 + r.next() * 0.1
            paint(outline(a, y0, a + 0.012, y0, x1 - 0.02, y1, x1 - 0.035, y1), 0x26281F, 0.9)
        } else if (f > 0.88) {
            paint(outline(x0, y0, x0 + 0.09, y0, x0, y0 + 0.07), 0x23251D)
        }
    }

    fun corrugatedMetal() {
        val w = 0.17
        val tones = if (isClean) intArrayOf(0xC7CED0, 0xAFB8BB, 0x949EA2, 0xE2E7E8) else intArrayOf(0x777C75, 0x5A5F59, 0x383C37, 0x969A90)
        rectangle(0.0, 0.0, length, WALL_HEIGHT, tones[1])
        var x = 0.0
        while (x < length) {
            rectangle(x, 0.0, x + w * 0.3, WALL_HEIGHT, tones[2])
            rectangle(x + w * 0.3, 0.0, x + w * 0.42, WALL_HEIGHT, tones[1])
            rectangle(x + w * 0.42, 0.0, x + w * 0.82, WALL_HEIGHT, tones[0])
            rectangle(x + w * 0.5, 0.0, x + w * 0.6, WALL_HEIGHT, tones[3], 0.7)
            x += w
        }
        for (z in listOf(1.02, 2.06)) {
            rectangle(0.0, z - 0.02, length, z, if (isClean) 0x7E888C else 0x1B1E1A, 0.8)
            var screw = w * 0.62
            while (screw < length) {
                paint(disc(screw, z + 0.05, 0.018, 7, 0.9), if (isClean) 0x7E888C else 0x22251F)
                screw += w * 3
            }
        }
        if (!isClean) rustyMetal(w)
    }

    private fun rustyMetal(w: Double) {
        repeat(times(length * 7)) {
            val wave = (r.next() * length / w).toInt()
            val x = wave * w + w * (0.05 + r.next() * 0.3)
            val top = if (r.next() < 0.5) 1.02 else if (r.next() < 0.5) 2.06 else WALL_HEIGHT
            val l = 0.15 + r.next() * r.next() * 1.1
            val v = 0.02 + r.next() * 0.05
            val run = outline(x - v, top, x + v, top, x + v * 0.5, top - l * 0.7, x, top - l, x - v * 0.6, top - l * 0.5)
            paint(run, if (r.next() < 0.5) 0x6B3F27 else 0x4B2D1C, 0.55)
        }
        repeat(times(length * 2)) {
            val rust = blob(r, r.next() * length, r.next() * 0.5, 0.2 + r.next() * 0.4, 0.1 + r.next() * 0.22, 11, 0.5)
            paint(rust, if (r.next() < 0.6) 0x5F3823 else 0x3C2417, 0.55)
        }
        repeat(times(length * 0.8)) {
            paint(blob(r, r.next() * length, 0.8 + r.next() * 1.8, 0.15 + r.next() * 0.3, 0.1 + r.next() * 0.2, 9, 0.5), 0x1A1D18, 0.25)
        }
    }

    private companion object {
        const val BONE = 0xDCDCCB
        const val BRICK_H = 0.155
        const val BRICK_W = 0.42
        const val JOINT = 0.017
        val CLEAN_BRICKS = intArrayOf(0xE6E4DC, 0xDFDDD5, 0xEAE8E1, 0xD9D7CF)
        val RIGHT_BRICKS = intArrayOf(0x62503F, 0x6A5342, 0x574637, 0x72604A, 0x4D4034, 0x605743)
        val LEFT_BRICKS = intArrayOf(0x735A46, 0x7B6048, 0x66503E, 0x806A50, 0x5A4838, 0x6D604A)
        val ANCHOR_HOLES = listOf(0.28 to 0.26, 0.72 to 0.26, 0.28 to 0.76, 0.72 to 0.76)
    }
}

/** Handgemalte Form auf den Ziegeln. */
internal class PaintMark(
    val shape: Outline,
    /** Anteil der Steine, auf denen die Farbe ganz fehlt. */
    val missing: Double = 0.012,
    val wear: Double = 0.22,
    val isLettering: Boolean = true,
)

/** Streifen über die ganze Wand und die Schablone „UG 1“ (Untergeschoss 1). */
internal fun stencilMarks(length: Double): List<PaintMark> {
    val out = ArrayList<PaintMark>()
    fun mark(vararg xy: Double) {
        out += PaintMark(xy)
    }
    fun block(x0: Double, y0: Double, x1: Double, y1: Double) {
        out += PaintMark(box(x0, y0, x1, y1))
    }
    out += PaintMark(outline(0.0, 1.285, length, 1.31, length, 1.43, 0.0, 1.415), missing = 0.07, wear = 0.3, isLettering = false)
    val z = 1.72
    val h = 0.78
    val t = 0.17
    // U
    val u = length * 0.506
    block(u, z + 0.2, u + t, z + h)
    block(u + 0.38, z + 0.2, u + 0.38 + t, z + h)
    mark(u, z + 0.16, u + 0.1, z, u + 0.25, z, u + 0.25, z + 0.16)
    mark(u + 0.3, z, u + 0.45, z, u + 0.55, z + 0.16, u + 0.3, z + 0.16)
    // G
    val g = u + 0.72
    block(g, z + 0.16, g + t, z + h - 0.16)
    mark(g, z + 0.12, g + 0.1, z, g + 0.27, z, g + 0.27, z + 0.15)
    mark(g, z + h - 0.12, g + 0.27, z + h - 0.15, g + 0.27, z + h, g + 0.1, z + h)
    mark(g + 0.32, z + h - 0.15, g + 0.55, z + h - 0.18, g + 0.55, z + h - 0.08, g + 0.46, z + h, g + 0.32, z + h)
    mark(g + 0.32, z, g + 0.55, z, g + 0.55, z + 0.34, g + 0.38, z + 0.34, g + 0.38, z + 0.15, g + 0.32, z + 0.15)
    block(g + 0.28, z + 0.28, g + 0.36, z + 0.4)
    // 1
    val i = u + 1.56
    block(i, z, i + t, z + h)
    mark(i - 0.16, z + h - 0.24, i - 0.03, z + h - 0.12, i - 0.03, z + h, i - 0.16, z + h - 0.11)
    return out
}
