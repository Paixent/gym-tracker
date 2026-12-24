package io.github.paixent.gymtracker.core.gymengine.geometry

/** Verschiebt und dreht Gerätekoordinaten in den Raum. Gedreht wird in Vierteln, auf dem Bildschirm im Uhrzeigersinn. */
internal class Placement private constructor(
    private val cos: Double,
    private val sin: Double,
    private val offsetX: Double,
    private val offsetY: Double,
    /** Fortlaufend gezählt, kann über 360 liegen. */
    @JvmField val yaw: Double,
) {
    fun point(x: Double, y: Double, z: Double) = Vec3(cos * x - sin * y + offsetX, sin * x + cos * y + offsetY, z)
    fun point(p: Vec3) = point(p.x, p.y, p.z)
    fun direction(d: Vec3) = Vec3(cos * d.x - sin * d.y, sin * d.x + cos * d.y, d.z)

    fun point(x: Double, y: Double, z: Double, out: Point3): Point3 =
        out.set(cos * x - sin * y + offsetX, sin * x + cos * y + offsetY, z)

    fun point(p: Point3, out: Point3): Point3 = point(p.x, p.y, p.z, out)

    fun direction(x: Double, y: Double, z: Double, out: Point3): Point3 = out.set(cos * x - sin * y, sin * x + cos * y, z)
    fun direction(d: Point3, out: Point3): Point3 = direction(d.x, d.y, d.z, out)

    /** Vom Raum zurück ins Gerät. */
    fun inverse(x: Double, y: Double, z: Double, out: Point3): Point3 {
        val dx = x - offsetX
        val dy = y - offsetY
        return out.set(cos * dx + sin * dy, cos * dy - sin * dx, z)
    }

    fun inverse(p: Point3, out: Point3): Point3 = inverse(p.x, p.y, p.z, out)

    /** Dieselbe Stelle, um [quarters] Viertel um ([centerX], [centerY]) weitergedreht. */
    fun turned(quarters: Int, centerX: Double, centerY: Double): Placement {
        var p = this
        repeat(quarters and 3) {
            p = Placement(-p.sin, p.cos, centerX + centerY - p.offsetY, centerY - centerX + p.offsetX, p.yaw + 90)
        }
        return p
    }

    companion object {
        /** Gerät mit Grundfläche [width] mal [depth], dessen Ecke im Raum bei ([x], [y]) liegt. */
        fun of(x: Double, y: Double, width: Double, depth: Double, rotation: Int): Placement = when (rotation and 3) {
            0 -> Placement(1.0, 0.0, x, y, 0.0)
            1 -> Placement(0.0, 1.0, x + depth, y, 90.0)
            2 -> Placement(-1.0, 0.0, x + width, y + depth, 180.0)
            else -> Placement(0.0, -1.0, x, y + width, 270.0)
        }
    }
}
