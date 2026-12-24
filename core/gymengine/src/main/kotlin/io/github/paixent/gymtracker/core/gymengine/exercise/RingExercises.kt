package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.equipment.Ring
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Übungen im Boxring.

private val SCHATTENBOXEN = Exercise("schattenboxen", "Schattenboxen") {
    station(Equipment.BOXRING, x = 2.1, y = 1.9, yaw = 8.0, z = Ring.FLOOR_Z)
    entry = Stand(2.1, 1.9, 0.0)
    seconds = 1.9
    hold = Hold.GLOVES
    stretchSeconds = 14.0
    base(STANDING) { knee(1.0, 0.2, 0.1); bend = 8.0 }
    move(STRAIGHTS)
}

private val HAKEN = Exercise("haken", "Haken und Aufwärtshaken") {
    station(Equipment.BOXRING, x = 2.1, y = 1.9, yaw = 8.0, z = Ring.FLOOR_Z)
    entry = Stand(2.1, 1.9, 0.0)
    seconds = 2.2
    hold = Hold.GLOVES
    stretchSeconds = 13.0
    base(STANDING) { knee(1.0, 0.2, 0.1); bend = 8.0 }
    move(HOOKS)
}

private val AUSWEICHEN = Exercise("ausweichen", "Ausweichen und Abtauchen") {
    station(Equipment.BOXRING, x = 2.1, y = 1.9, yaw = 8.0, z = Ring.FLOOR_Z)
    entry = Stand(2.1, 1.9, 0.0)
    seconds = 1.9
    hold = Hold.GLOVES
    handsOnChest()
    stretchSeconds = 12.0
    base(STANDING) { knee(1.0, 0.3, 0.1); hand(0.3, 0.13, 0.1); elbow(0.1, 0.3, -1.0) }
    move { phase ->
        val s = sin(2 * PI * phase)
        val c = cos(2 * PI * phase)
        val d = c * c
        hips(-0.04 * d, 0.9 - 0.24 * d)
        hipsSide = 0.17 * s
        lean = 12 + 16 * d
        head = 2 + 4 * d
        bend = 8.0
        twist = -22 + 16 * s
        onLeft { foot(0.24, 0.15, 0.0); toes = 10.0 }
        onRight { foot(-0.24, 0.18, 0.03); pitch = 20.0; toes = 30.0 }
    }
}

private val BEINARBEIT = Exercise("beinarbeit", "Beinarbeit") {
    station(Equipment.BOXRING, x = 2.1, y = 1.9, yaw = 8.0, z = Ring.FLOOR_Z)
    entry = Stand(2.1, 1.9, 0.0)
    seconds = 3.2
    hold = Hold.GLOVES
    stretchSeconds = 13.0
    base(STANDING) { knee(1.0, 0.2, 0.1); bend = 8.0 }
    move(FOOTWORK)
}

private val SEILSPRINGEN = Exercise("seilspringen", "Seilspringen") {
    station(Equipment.BOXRING, x = 2.1, y = 1.9, yaw = 20.0, z = Ring.FLOOR_Z)
    entry = Stand(2.1, 1.9, 0.0)
    seconds = 0.6
    hold = Hold.JUMP_ROPE
    stretchSeconds = 13.0
    base(STANDING) { foot(0.0, 0.08, 0.0); toes = 5.0; elbow(-0.7, 0.4, -0.6); grip(0.2, 1.0, 0.0) }
    move { phase ->
        val hop = sin(PI * ((phase - 0.64) / 0.36 + 0.11).coerceIn(0.0, 1.0))
        val landed = 1 - abs(hop)
        hips(0.0, 0.935 + 0.075 * hop - 0.02 * landed)
        foot(0.0, 0.08, 0.075 * hop)
        pitch = 8 + 24 * hop
        hand(0.12, 0.4, 0.98 + 0.05 * hop)
        lean = 3.0
    }
}

internal val RING_EXERCISES: List<Exercise> = listOf(
    SCHATTENBOXEN, HAKEN, AUSWEICHEN, BEINARBEIT, SEILSPRINGEN,
)
