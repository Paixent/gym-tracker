package io.github.paixent.gymtracker.core.gymengine.geometry

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Veränderlicher Punkt für die Bildschleife. Alle Rechnungen schreiben in ein vorhandenes Objekt. */
internal class Point3(@JvmField var x: Double = 0.0, @JvmField var y: Double = 0.0, @JvmField var z: Double = 0.0) {
    val length: Double get() = sqrt(x * x + y * y + z * z)

    fun set(x: Double, y: Double, z: Double): Point3 {
        this.x = x
        this.y = y
        this.z = z
        return this
    }

    fun set(o: Point3): Point3 = set(o.x, o.y, o.z)
    fun set(o: Vec3): Point3 = set(o.x, o.y, o.z)

    fun add(o: Point3): Point3 = set(x + o.x, y + o.y, z + o.z)
    fun scale(s: Double): Point3 = set(x * s, y * s, z * s)

    /** a - b */
    fun difference(a: Point3, b: Point3): Point3 = set(a.x - b.x, a.y - b.y, a.z - b.z)

    /** a + v * s */
    fun along(a: Point3, v: Point3, s: Double): Point3 = set(a.x + v.x * s, a.y + v.y * s, a.z + v.z * s)

    fun mix(a: Point3, b: Point3, t: Double): Point3 =
        set(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)

    fun middle(a: Point3, b: Point3): Point3 = set((a.x + b.x) / 2, (a.y + b.y) / 2, (a.z + b.z) / 2)

    fun cross(a: Point3, b: Point3): Point3 =
        set(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)

    fun normalize(): Point3 {
        val l = length
        return if (l == 0.0) this else scale(1 / l)
    }

    infix fun dot(o: Point3): Double = x * o.x + y * o.y + z * o.z

    /** Dreht ([forward], [side], [up]) um [yaw] Grad um die Hochachse. */
    fun setTurned(yaw: Double, forward: Double, side: Double, up: Double): Point3 {
        val c = cos(radians(yaw))
        val s = sin(radians(yaw))
        return set(forward * c - side * s, forward * s + side * c, up)
    }
}
