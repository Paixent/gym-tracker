package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.solid.Part

/** Findet das Gerät unter dem Finger. */
internal class ItemFinder(private val renderer: PartRenderer) {
    /** Zuerst was genau getroffen ist, dann Kleines dicht daneben, sonst was auf dem Feld steht. */
    fun find(s: Scenery, camera: Camera, x: Double, y: Double): Exhibit? {
        val exhibits = s.furnishing.exhibits
        val px = x * camera.density
        val py = y * camera.density
        renderer.prepare(camera.view, camera.density)
        for (e in exhibits) {
            e.updateFixed(renderer, camera.view)
            e.machine.moving.forEach(renderer::update)
        }
        val nearby = 9 * camera.density
        val small = 60 * camera.density
        return exhibits.findLast { e -> e.hasPart { isInside(it, px, py) } }
            ?: exhibits.findLast { e -> e.hasPart { isInBox(it, px, py, nearby) && it.right - it.left < small } }
            ?: camera.floorX(x, y).let { fx ->
                val fy = camera.floorY(x, y)
                exhibits.find { fx >= it.footprint.x && fx < it.footprint.x + it.footprint.width && fy >= it.footprint.y && fy < it.footprint.y + it.footprint.depth }
            }
    }

    private inline fun Exhibit.hasPart(fits: (Part) -> Boolean) = machine.fixed.any(fits) || machine.moving.any(fits)

    private fun isInBox(p: Part, x: Double, y: Double, margin: Double) =
        x >= p.left - margin && x <= p.right + margin && y >= p.top - margin && y <= p.bottom + margin

    private fun isInside(p: Part, x: Double, y: Double): Boolean {
        if (!isInBox(p, x, y, 0.0)) return false
        val s = p.outline
        val n = p.outlineSize
        var isIn = false
        var j = n - 1
        for (i in 0 until n) {
            val xa = s[2 * i].toDouble()
            val ya = s[2 * i + 1].toDouble()
            val xb = s[2 * j].toDouble()
            val yb = s[2 * j + 1].toDouble()
            if ((ya > y) != (yb > y) && x < (xb - xa) * (y - ya) / (yb - ya) + xa) isIn = !isIn
            j = i
        }
        return isIn
    }
}
