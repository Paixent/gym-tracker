package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.Cell
import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.distance

internal const val WALL_HEIGHT = 3.1

/** Tür in der linken Wand. */
internal class Doorway(size: RoomSize) {
    val fromY = size.depth - 1.95
    val toY = size.depth - 1.05
    val middleY = size.depth - 1.5
    val height = 2.04

    /** Das Feld davor bleibt immer frei. */
    val cell = Cell(0, size.depth - 2)
}

/** Lampe und ihr Lichtkreis. */
internal class Lamp(size: RoomSize, private val strength: Double = 1.0) {
    val x = size.width * 0.56
    val y = size.depth * 0.5

    /** Größe des Raums im Verhältnis zu 8 x 8. */
    val scale = (size.width + size.depth) / 16.0

    /** Höhe der Aufhängung. Weiter hinten im Bild heißt höher, damit sie oben mittig hängt. */
    val z = (x + y) / 2 + 2.5
    val bulbZ = z - 0.5
    private val innerRadius = 1.6 * scale
    private val outerRadius = 6.8 * scale

    /** Helligkeit in den Ecken. In großen Räumen etwas mehr, sonst wäre dort alles schwarz. */
    private val darkest = 0.46 + 0.12 * bigness

    /** 0 bis 1, ab wann ein Raum als groß gilt. */
    val bigness: Double get() = ((scale - 0.9) / 0.5).coerceIn(0.0, 1.0)

    /** Helligkeit an einer Stelle, 1 ist unverändert. */
    fun brightnessAt(x: Double, y: Double): Double {
        val t = ((distance(x, y, this.x, this.y) - innerRadius) / (outerRadius - innerRadius)).coerceIn(0.0, 1.0)
        return strength * (1 - (1 - darkest) * t * t * (3 - 2 * t))
    }

    fun point(z: Double) = Vec3(x, y, z)

    fun isAsStrongAs(o: Lamp): Boolean = strength == o.strength
}
