package io.github.paixent.gymtracker.core.gymengine.geometry

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Unveränderlicher Punkt oder Vektor in Feldern: x läuft auf dem Bildschirm nach rechts unten, y nach links unten, z nach oben.
 * Nur zum einmaligen Bauen von Körpern und Räumen. In der Bildschleife rechnet [Point3], damit nichts angelegt wird.
 */
internal class Vec3(@JvmField val x: Double, @JvmField val y: Double, @JvmField val z: Double) {
    /**
     * Gerundet wie im Browser. An Fasen mit genau 45 Grad entscheidet die letzte Stelle über den Ton,
     * nur so bleibt das Bild dasselbe wie in der Simulation.
     */
    val length: Double
        get() {
            val largest = maxOf(abs(x), abs(y), abs(z))
            if (largest == 0.0) return 0.0
            var sum = 0.0
            var lost = 0.0
            fun add(v: Double) {
                val part = v / largest * (v / largest) - lost
                val next = sum + part
                lost = next - sum - part
                sum = next
            }
            add(x)
            add(y)
            add(z)
            return sqrt(sum) * largest
        }

    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    infix fun dot(o: Vec3): Double = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)

    /** Länge 1. Der Nullvektor bleibt, wie er ist. */
    fun normalized(): Vec3 {
        val l = length
        return if (l == 0.0) this else this * (1 / l)
    }

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)
        val X = Vec3(1.0, 0.0, 0.0)
        val Y = Vec3(0.0, 1.0, 0.0)
        val Z = Vec3(0.0, 0.0, 1.0)

        /** Richtung zum Betrachter. */
        val VIEWER = Vec3(1.0, 1.0, 1.0).normalized()

        /** Richtung zum Licht. */
        val LIGHT = Vec3(-0.5, 0.34, 0.8).normalized()
    }
}

internal fun List<Vec3>.mean(): Vec3 {
    var x = 0.0
    var y = 0.0
    var z = 0.0
    for (p in this) {
        x += p.x
        y += p.y
        z += p.z
    }
    val s = 1.0 / size
    return Vec3(x * s, y * s, z * s)
}
