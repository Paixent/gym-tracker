package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.geometry.COS30

/** Vom Raum auf den Bildschirm: [scale] Bildpunkte je Feld, der Punkt (0, 0, 0) liegt bei ([originX], [originY]). */
internal class Projection(@JvmField var scale: Double = 1.0, @JvmField var originX: Double = 0.0, @JvmField var originY: Double = 0.0) {
    fun x(x: Double, y: Double): Double = (x - y) * (scale * COS30) + originX
    fun y(x: Double, y: Double, z: Double): Double = ((x + y) * 0.5 - z) * scale + originY
}
