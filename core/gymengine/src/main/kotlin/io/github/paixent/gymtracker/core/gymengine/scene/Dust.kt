package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.room.ClutterPiece
import io.github.paixent.gymtracker.core.gymengine.room.Doorway
import io.github.paixent.gymtracker.core.gymengine.room.Lamp
import kotlin.math.min

/** Staubwolken, die beim Renovieren kurz aufsteigen, dort wo sich etwas geändert hat. */
internal class Dust(done: List<Job>, private val size: RoomSize, private val door: Doorway, private val lamp: Lamp, clutter: List<ClutterPiece>) {
    private class Puff(@JvmField val x: Double, @JvmField val y: Double, @JvmField val z: Double, @JvmField val size: Double)

    private val puffs: List<Puff> = done.flatMap { puffsOf(it, clutter) }.take(160)
    private val path = Contours()

    private fun puffsOf(job: Job, clutter: List<ClutterPiece>): List<Puff> {
        val r = SeededRandom(job.id.length * 97 + 5)
        val out = ArrayList<Puff>()
        fun rise(count: Double, size: Double = 0.42, at: (Double, Double) -> Triple<Double, Double, Double>) {
            var i = 0
            while (i++ < count) {
                val (x, y, z) = at(r.next(), r.next())
                out += Puff(x, y, z, size * (0.6 + r.next() * 0.8))
            }
        }
        val width = size.width.toDouble()
        val depth = size.depth.toDouble()
        when (job) {
            Job.MUELL -> for (c in clutter) rise(5.0) { a, b -> Triple(c.x0 + a * (c.x1 - c.x0), c.y0 + b * (c.y1 - c.y0), 0.15) }
            Job.SCHIMMEL, Job.WAENDE -> {
                rise(width * 2.2, 0.5) { a, b -> Triple(a * width, 0.1, 0.1 + b * b * 2.6) }
                rise(depth * 2.2, 0.5) { a, b -> Triple(0.1, a * depth, 0.1 + b * b * 2.6) }
            }
            Job.ROHR -> {
                rise(depth * 2, 0.3) { a, _ -> Triple(0.15, a * depth, 2.75) }
                rise(6.0) { a, b -> Triple(0.2 + a * 0.4, 1.8 + b * 0.7, 0.1) }
            }
            Job.LICHT -> rise(7.0, 0.3) { a, b -> Triple(lamp.x + a - 0.5, lamp.y + b - 0.5, lamp.z - 0.6) }
            Job.BODEN -> rise(width * depth * 0.8, 0.6) { a, b -> Triple(a * width, b * depth, 0.05) }
            Job.FENSTER -> rise(12.0, 0.34) { a, b -> Triple(0.1, 0.6 + a * 1.2, 1.95 + b * 0.5) }
            Job.TUER -> rise(14.0, 0.36) { a, b -> Triple(0.15, door.fromY + a * 0.9, b * 2) }
        }
        return out
    }

    /** [progress] läuft von 0 bis 1. */
    fun paint(pen: Pen, view: Projection, progress: Double) {
        for (i in puffs.indices) {
            val t = progress * 1.25 - i % 5 * 0.05
            if (t <= 0 || t >= 1) continue
            val p = puffs[i]
            val e = 1 - (1 - t) * (1 - t)
            val x = view.x(p.x, p.y)
            val y = view.y(p.x, p.y, p.z + 0.35 * e)
            val radius = p.size * (0.35 + 0.8 * e) * view.scale
            val alpha = (0.5 * min(1.0, t * 6) * (1 - t)).toFloat()
            circle(pen, x, y, radius, DARK, alpha)
            circle(pen, x - 0.16 * radius, y - 0.16 * radius, radius * 0.78, LIGHT, alpha)
        }
    }

    private fun circle(pen: Pen, x: Double, y: Double, radius: Double, color: Int, alpha: Float) {
        path.clear()
        path.ellipse(x.toFloat(), y.toFloat(), radius.toFloat(), radius.toFloat())
        pen.fill(path, color, alpha)
    }

    private companion object {
        const val DARK = 0x6E6A58
        const val LIGHT = 0xACA78F
    }
}
