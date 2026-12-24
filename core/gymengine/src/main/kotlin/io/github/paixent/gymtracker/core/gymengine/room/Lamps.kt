package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.outline
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.render.Glow
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** Kabel reichen so weit nach oben, dass man ihr Ende nie sieht. */
private const val CABLE_LENGTH = 9.0

/** Lichthof aus übereinander liegenden Ellipsen, die äußerste zuerst. */
private fun halo(target: Drawing, x: Double, y: Double, radii: List<Double>, corners: Int, step: Double, color: Int, alpha: (Int) -> Double) {
    val k = FlatPainter.ROOM_SCALE
    radii.forEachIndexed { i, r ->
        target.polygon(outline(corners) { x + r * k * cos(it * step) to y + r * k * 0.95 * sin(it * step) }, color, alpha(i))
    }
}

/** Kellerlampe mit Drahtkorb. */
internal fun cageLamp(painter: FlatPainter, lamp: Lamp): Drawing {
    val out = Drawing()
    val z = lamp.bulbZ
    val center = lamp.point(z)
    halo(
        out, painter.screenX(center), painter.screenY(center) + 0.16 * FlatPainter.ROOM_SCALE,
        List(9) { 1.25 - it * 0.125 }, 28, 0.2244, 0xE9E58F,
    ) { 0.022 + it * 0.004 }
    val build = SolidBuilder()
    fun at(height: Double) = lamp.point(z + height)
    build.rod(at(0.16), at(CABLE_LENGTH), 0.012, CABLE, corners = 6)
    build.rod(at(0.09), at(0.22), 0.055, SHADE, 0.04, 12)
    build.rod(at(0.02), at(0.09), 0.21, SHADE, 0.08, 18)
    build.rod(at(-0.1), at(0.02), 0.1, BULB, corners = 14)
    build.rod(at(-0.17), at(-0.1), 0.055, BULB, 0.1, 14)
    painter.solids(out, build.solids)
    for (i in 0 until 8) {
        val a = i * PI / 4 + 0.2
        if (cos(a) + sin(a) < -0.2) continue // hinter der Birne
        fun wire(radius: Double, height: Double) = Vec3(lamp.x + radius * cos(a), lamp.y + radius * sin(a), z + height)
        val cage = SolidBuilder()
        cage.tube(wire(0.135, 0.02), wire(0.135, -0.12), 0.013, POST)
        cage.tube(wire(0.135, -0.12), wire(0.05, -0.22), 0.013, POST)
        painter.solids(out, cage.solids)
    }
    return out
}

/** Nackte Glühbirne im heruntergekommenen Keller: [fitting] bleibt gleich, [glow] flackert darüber. */
internal class BareBulb(painter: FlatPainter, lamp: Lamp) {
    val fitting = Drawing()
    val glow = Drawing()

    init {
        val z = lamp.bulbZ
        fun at(height: Double) = lamp.point(z + height)
        fun SolidBuilder.bulb(brightness: Double) {
            rod(at(-0.08), at(0.0), 0.075, DULL_BULB, 0.035, 14).brightness = brightness
            rod(at(-0.15), at(-0.08), 0.04, DULL_BULB, 0.075, 14).brightness = brightness
        }
        val build = SolidBuilder()
        build.rod(at(0.1), at(CABLE_LENGTH), 0.012, CABLE, corners = 6)
        build.rod(at(0.0), at(0.13), 0.045, SHADE, 0.03, 12)
        build.bulb(0.5)
        painter.solids(fitting, build.solids)
        val center = at(-0.08)
        halo(glow, painter.screenX(center), painter.screenY(center), List(7) { 0.86 - it * 0.115 }, 26, 0.2417, 0xE8B55A) { 0.03 + it * 0.006 }
        painter.solids(glow, SolidBuilder().apply { bulb(1.0) }.solids)
    }
}

/**
 * Flackern der alten Glühbirne: alle paar Sekunden zwei weiche Aussetzer, nie ein Blitzen.
 * [brightness] ist 1 im Normalfall.
 */
internal object Flicker {
    private const val WINDOW = 6.5
    private const val LENGTH = 1.1

    private fun startIn(window: Int): Double = window * 73 % 41 / 10.0

    fun brightness(seconds: Double): Double {
        val window = floor(seconds / WINDOW).toInt()
        val t = seconds - window * WINDOW - startIn(window)
        if (t < 0 || t >= LENGTH) return 1.0
        return 1 - dip(t, 0.16, 0.12, 0.55) - dip(t, 0.62, 0.2, 0.8)
    }

    /** Sekunden bis zum nächsten Aussetzer, 0 mittendrin. */
    fun wait(seconds: Double): Double {
        val window = floor(seconds / WINDOW).toInt()
        val t = seconds - window * WINDOW - startIn(window)
        return if (t < 0) -t else if (t >= LENGTH) (window + 1) * WINDOW + startIn(window + 1) - seconds else 0.0
    }

    private fun dip(t: Double, middle: Double, width: Double, depth: Double): Double {
        val d = (t - middle) / width
        return if (d * d >= 1) 0.0 else depth * (1 - d * d)
    }
}

/** Lichtkreis unter der Lampe und dunkle Ecken. */
internal fun paintLight(painter: FlatPainter, target: Drawing, lamp: Lamp, width: Double, depth: Double, isDull: Boolean) {
    val h = WALL_HEIGHT
    val floor = listOf(Vec3(0.0, 0.0, 0.0), Vec3(width, 0.0, 0.0), Vec3(width, depth, 0.0), Vec3(0.0, depth, 0.0))
    val left = listOf(Vec3(0.0, 0.0, 0.0), Vec3(0.0, depth, 0.0), Vec3(0.0, depth, h), Vec3(0.0, 0.0, h))
    val right = listOf(Vec3(0.0, 0.0, 0.0), Vec3(width, 0.0, 0.0), Vec3(width, 0.0, h), Vec3(0.0, 0.0, h))

    fun pool(x: Double, y: Double, radius: Double, stops: List<LightStop>, vararg areas: List<Vec3>) {
        val inside = Contours()
        for (a in areas) {
            for (p in a) inside.point(painter.screenX(p).toFloat(), painter.screenY(p).toFloat())
            inside.endContour()
        }
        val center = Vec3(x, y, 0.0)
        target.glow(
            Glow(
                painter.screenX(center).toFloat(), painter.screenY(center).toFloat(),
                (radius * sqrt(1.5) * FlatPainter.ROOM_SCALE).toFloat(), (radius * sqrt(0.5) * FlatPainter.ROOM_SCALE).toFloat(),
                FloatArray(stops.size) { stops[it].offset.toFloat() },
                IntArray(stops.size) { stops[it].color },
                FloatArray(stops.size) { stops[it].alpha.toFloat() },
                inside,
            ),
        )
    }

    val s = lamp.scale
    if (isDull) {
        pool(lamp.x, lamp.y, 2.4 * s, DULL_LIGHT, floor)
    } else {
        pool(lamp.x, lamp.y, 3.5 * s, BRIGHT_LIGHT, floor)
    }
    val shade = if (isDull) doubleArrayOf(0.2, 0.25, 0.42, 0.76) else doubleArrayOf(0.0, 0.04, 0.3, 0.72)
    val shadow = listOf(
        LightStop(0.0, SHADOW, shade[0]),
        LightStop(0.34, SHADOW, shade[1]),
        LightStop(0.62, SHADOW, hundredths(shade[2] - 0.12 * lamp.bigness)),
        LightStop(1.0, SHADOW, hundredths(shade[3] - 0.24 * lamp.bigness)),
    )
    pool(lamp.x - 1.3 * s, lamp.y - 1.3 * s, 6.6 * s, shadow, floor, left, right)
}

private class LightStop(val offset: Double, val color: Int, val alpha: Double)

private const val SHADOW = 0x050803
private val BRIGHT_LIGHT = listOf(LightStop(0.0, 0xE2E08C, 0.30), LightStop(0.4, 0xDCDE8C, 0.17), LightStop(1.0, 0xC8D282, 0.0))
private val DULL_LIGHT = listOf(LightStop(0.0, 0xE0AA54, 0.24), LightStop(0.4, 0xCE9E54, 0.12), LightStop(1.0, 0xBE9654, 0.0))

private fun hundredths(v: Double): Double = Math.round(v * 100) / 100.0
