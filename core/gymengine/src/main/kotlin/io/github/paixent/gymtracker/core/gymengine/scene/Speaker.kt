package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.equipment.Cone
import io.github.paixent.gymtracker.core.gymengine.equipment.Led
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.equipment.SOUND_LAYOUTS
import io.github.paixent.gymtracker.core.gymengine.geometry.COS30
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Glow
import io.github.paixent.gymtracker.core.gymengine.render.Image
import io.github.paixent.gymtracker.core.gymengine.render.Images
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.render.blue
import io.github.paixent.gymtracker.core.gymengine.render.green
import io.github.paixent.gymtracker.core.gymengine.render.red
import io.github.paixent.gymtracker.core.gymengine.render.rgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Alles an einer aufgestellten Musikanlage, was sich mit der Musik bewegt. Es liegt über dem fertigen Bild des Geräts. */
internal class Speaker(machine: Machine) {
    private val layout = SOUND_LAYOUTS[machine.level - 1]
    private val placement = machine.placement
    private val shadeRow = machine.fixed[0].shadeRow

    // Nur was die Kamera sieht, in Feldern auf dem Bildschirm
    private val cones = layout.cones.filter { isSeen(it.normal) }.map(::FlatCone)
    private val leds = layout.leds.filter { isSeen(Vec3.Y) }.map(::FlatLed)
    private val origins = layout.noteOrigins.map { flat(placement.point(it)) }
    private val hasLeds = leds.isNotEmpty()
    val hasStageLight = layout.hasStageLight

    private val path = Contours()
    private val spot = Point3()

    private class Flat(@JvmField val x: Double, @JvmField val y: Double)

    private fun flat(p: Vec3) = Flat((p.x - p.y) * COS30, (p.x + p.y) / 2 - p.z)

    private fun isSeen(normal: Vec3): Boolean = placement.direction(normal).let { it.x + it.y + it.z > 0.1 }

    private inner class FlatCone(cone: Cone) {
        val center = flat(placement.point(cone.center))
        val side = flat(placement.direction(if (cone.normal.x != 0.0) Vec3.Y else Vec3.X))
        val out = flat(placement.direction(cone.normal))
        val radius = cone.radius
        val isTweeter = cone.isTweeter
    }

    private inner class FlatLed(led: Led) {
        val index = led.index
        val level = led.level

        /** Null heißt: in der Farbe der Lampen. */
        val material = led.material.takeIf { it != Material.SCREEN }
        val corners = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).map { (i, j) ->
            flat(placement.point(led.center.x + i * led.halfWidth, led.center.y, led.center.z + j * led.halfHeight))
        }
    }

    /** Membranen und Lämpchen. [beat] zählt die Schläge seit dem Anfang, [STILL] ist ein ruhiges Bild. */
    fun paintFront(pen: Pen, view: Projection, palette: Palette, beat: Double, lampColor: Int) {
        val isStill = beat < 0
        for (i in cones.indices) {
            val c = cones[i]
            val push = if (isStill) 0.35 else if (c.isTweeter) 0.65 * kick(beat * 2 + 0.5, 5.0) else kick(beat, 3.6)
            ring(pen, view, c, 0.0, c.radius, palette.color(Material.RUBBER, 2, shadeRow))
            ring(pen, view, c, 0.03 * push, c.radius * (0.78 + 0.16 * push), palette.color(Material.STACK, 2, shadeRow))
            ring(pen, view, c, 0.05 * push, c.radius * (0.6 + 0.16 * push), palette.color(Material.STACK, 1, shadeRow))
            ring(pen, view, c, 0.07 * push, c.radius * (0.26 + 0.12 * push), palette.color(Material.STACK, 0, shadeRow))
        }
        if (!hasLeds) return
        val half = max(0, floor(beat * 2).toInt())
        val volume = if (isStill) 0.6 else 0.35 + 0.65 * max(kick(beat, 3.0), 0.7 * kick(beat * 2 + 0.5, 4.0))
        for (i in leds.indices) {
            val l = leds[i]
            val isOn = if (l.level > 0) volume + 0.12 * sin(half * 1.7 + l.index) > l.level else isStill || (half + l.index) % 3 != 0
            if (!isOn) continue
            path.clear()
            for (j in 0 until 4) {
                val p = l.corners[j]
                path.point((p.x * view.scale + view.originX).toFloat(), (p.y * view.scale + view.originY).toFloat())
            }
            path.endContour()
            pen.fill(path, if (l.material != null) palette.color(l.material, 0, FULL_LIGHT) else lampColor)
        }
    }

    private fun ring(pen: Pen, view: Projection, c: FlatCone, out: Double, radius: Double, color: Int) {
        val x = (c.center.x + c.out.x * out) * view.scale + view.originX
        val y = (c.center.y + c.out.y * out) * view.scale + view.originY
        val r = radius * view.scale
        path.clear()
        for (i in 0 until RING_CORNERS) {
            val along = RING_COS[i] * r
            val up = RING_SIN[i] * r
            path.point((x + c.side.x * along).toFloat(), (y + c.side.y * along - up).toFloat())
        }
        path.endContour()
        pen.fill(path, color)
    }

    /** Zwei Lichtflecken der großen Anlage wandern über den Boden. */
    fun paintStageLight(pen: Pen, view: Projection, beat: Double, glow: Image) {
        val b = max(0.0, beat)
        val k = view.scale
        val alpha = 0.3 + 0.14 * if (beat < 0) 0.0 else kick(beat, 3.0)
        for (i in 0 until 2) {
            val w = b / 9 + i * 0.5
            placement.point(1 + 1.05 * sin(w * 2 * PI), 1.8 + 0.5 * cos(w * 2 * PI * 0.7 + i), 0.0, spot)
            val left = view.x(spot.x, spot.y) - LIGHT_RADIUS * 1.2247 * k
            val top = view.y(spot.x, spot.y, 0.0) - LIGHT_RADIUS * 0.7071 * k
            pen.image(glow, left.toFloat(), top.toFloat(), (LIGHT_RADIUS * 2.4495 * k).toFloat(), (LIGHT_RADIUS * 1.4142 * k).toFloat(), alpha.toFloat())
        }
    }

    /** Noten steigen aus den Boxen auf. [beatSeconds] ist die Länge eines Schlags. */
    fun paintNotes(pen: Pen, view: Projection, palette: Palette, beat: Double, beatSeconds: Double) {
        if (beat < 0) {
            for (i in origins.indices) note(pen, view, palette, origins[i], i + 1, 0.35, 0.85)
            return
        }
        var i = floor(beat * layout.noteRate).toInt()
        while (i >= 0) {
            val age = (beat - i / layout.noteRate) * beatSeconds
            if (age > NOTE_SECONDS) break
            val u = age / NOTE_SECONDS
            note(pen, view, palette, origins[i % origins.size], i, u, 0.9 * min(1.0, min(u * 7, (1 - u) * 2.4)))
            i--
        }
    }

    private fun note(pen: Pen, view: Projection, palette: Palette, from: Flat, number: Int, way: Double, alpha: Double) {
        val k = view.scale
        val size = layout.noteSize * k
        val x = (from.x + sin(number * 2.4 + way * 4) * 0.12 + (number * 37 % 11 - 5) * 0.035) * k + view.originX
        val y = (from.y - 0.12 - way * 1.05) * k + view.originY
        val isPair = number % 3 == 1
        noteShape(x, y, size, 0.028 * k, isPair)
        pen.fill(path, palette.color(Material.ACCENT, 2, FULL_LIGHT), alpha.toFloat())
        noteShape(x, y, size, 0.0, isPair)
        pen.fill(path, palette.color(Material.BONE, 0, FULL_LIGHT), alpha.toFloat())
    }

    /** Einzelne oder doppelte Note, um [edge] Bildpunkte dicker. */
    private fun noteShape(x: Double, y: Double, z: Double, edge: Double, isPair: Boolean) {
        path.clear()
        for (i in 0 until if (isPair) 2 else 1) {
            val at = i * 0.62
            head(x + at * z, y, 0.21 * z + edge, 0.15 * z + edge)
            rectangle(x + (at + 0.13) * z - edge, y - 0.72 * z - edge, 0.075 * z + 2 * edge, 0.72 * z + edge)
        }
        if (isPair) {
            rectangle(x + 0.13 * z - edge, y - 0.78 * z - edge, 0.695 * z + 2 * edge, 0.16 * z + 2 * edge)
        } else {
            path.point((x + 0.13 * z - edge).toFloat(), (y - 0.74 * z - edge).toFloat())
            path.point((x + 0.46 * z + edge).toFloat(), (y - 0.5 * z).toFloat())
            path.point((x + 0.42 * z + edge).toFloat(), (y - 0.26 * z + edge).toFloat())
            path.point((x + 0.13 * z - edge).toFloat(), (y - 0.5 * z + edge).toFloat())
            path.endContour()
        }
    }

    private fun rectangle(x: Double, y: Double, width: Double, height: Double) =
        path.rectangle(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat())

    /** Schräg liegender Notenkopf. */
    private fun head(x: Double, y: Double, radiusX: Double, radiusY: Double) {
        for (i in 0 until RING_CORNERS) {
            val u = radiusX * RING_COS[i]
            val v = radiusY * RING_SIN[i]
            path.point((x + u * HEAD_COS - v * HEAD_SIN).toFloat(), (y + u * HEAD_SIN + v * HEAD_COS).toFloat())
        }
        path.endContour()
    }

    companion object {
        /** Statt eines Takts: Musik läuft, das Bild bleibt ruhig. */
        const val STILL = -1.0
        private const val NOTE_SECONDS = 2.3
        private const val LIGHT_RADIUS = 0.95
        private const val RING_CORNERS = 16
        private val RING_COS = DoubleArray(RING_CORNERS) { cos(it * 2 * PI / RING_CORNERS) }
        private val RING_SIN = DoubleArray(RING_CORNERS) { sin(it * 2 * PI / RING_CORNERS) }
        private val HEAD_COS = cos(-0.35)
        private val HEAD_SIN = sin(-0.35)
        private val FULL_LIGHT = Palette.row(1.0)

        /** Anschlag, der bis zum nächsten Schlag abklingt. */
        private fun kick(beat: Double, speed: Double): Double = exp(-speed * (beat - floor(beat)))

        /** Die Akzentfarbe als Lampe: gleicher Farbton, volle Helligkeit. */
        fun lampColor(accent: Int): Int {
            val f = 236.0 / max(1, max(red(accent), max(green(accent), blue(accent)))) * 0.92
            return rgb(red(accent) * f + 18, green(accent) * f + 18, blue(accent) * f + 18)
        }

        /** Weicher Lichtfleck für [paintStageLight]. */
        fun paintGlow(images: Images, color: Int): Image = images.paint(96, 96) { pen ->
            pen.glow(Glow(48f, 48f, 48f, 48f, floatArrayOf(0f, 0.45f, 1f), intArrayOf(color, color, color), floatArrayOf(1f, 0.533f, 0f)))
        }
    }
}

/** Boden eines Raums als Umriss auf dem Bildschirm. */
internal fun Contours.addFloor(view: Projection, size: RoomSize) {
    val w = size.width.toDouble()
    val d = size.depth.toDouble()
    point(view.x(0.0, 0.0).toFloat(), view.y(0.0, 0.0, 0.0).toFloat())
    point(view.x(w, 0.0).toFloat(), view.y(w, 0.0, 0.0).toFloat())
    point(view.x(w, d).toFloat(), view.y(w, d, 0.0).toFloat())
    point(view.x(0.0, d).toFloat(), view.y(0.0, d, 0.0).toFloat())
    endContour()
}
