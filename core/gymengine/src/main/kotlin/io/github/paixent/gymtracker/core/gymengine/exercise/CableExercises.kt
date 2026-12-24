package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.equipment.CableStation
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import kotlin.math.PI
import kotlin.math.sin

// Übungen am Kabelzug.

private val TRIZEPS_KABEL = Exercise("trizeps_kabel", "Trizepsdrücken am Kabel") {
    station(Equipment.KABELZUG, x = 1.02, y = CableStation.Y + 0.1, yaw = 180.0)
    entry = Stand(1.02, CableStation.Y + 0.22, 180.0)
    seconds = 2.0
    hold = Hold.ROPE
    pulleyHeights = doubleArrayOf(2.3, 1.4)
    usesRightPulley = false
    base(STANDING) { foot(0.0, 0.13, 0.0); lean = 13.0; head = 6.0; elbow(-1.0, 0.1, -0.2); grip(0.0, 1.0, 0.0) }
    key(0.0) { arm(4.0, 7.0, 116.0) }
    key(0.36, until = 0.46) { arm(-2.0, 7.0, 12.0) }
    backToStart(0.94)
}

private val KABEL_FLIEGENDE = Exercise("kabel_fliegende", "Fliegende am Kabelzug") {
    station(Equipment.KABELZUG, x = 1.5, y = 1.22, yaw = 90.0)
    entry = Stand(1.5, 1.3, 90.0)
    seconds = 2.6
    hold = Hold.HANDLES
    pulleyHeights = doubleArrayOf(2.1, 2.1)
    base(STANDING) { foot(0.0, 0.15, 0.0); hips(0.0, 0.955); lean = 16.0; head = 8.0; elbow(-0.6, 1.0, 0.1); grip(0.0, 0.0, 1.0) }
    key(0.0) { hand(0.1, 0.8, 1.4); bend = -6.0 }
    key(0.38, until = 0.48) { hand(0.56, 0.09, 1.12); bend = 6.0 }
    backToStart(0.94)
}

private val FACEPULL = Exercise("facepull", "Face Pull") {
    station(Equipment.KABELZUG, x = 1.42, y = CableStation.Y + 0.1, yaw = 180.0)
    entry = Stand(1.42, CableStation.Y + 0.22, 180.0)
    seconds = 2.0
    hold = Hold.ROPE
    pulleyHeights = doubleArrayOf(1.75, 1.4)
    usesRightPulley = false
    base(STANDING) { foot(0.0, 0.16, 0.0); grip(0.0, 0.0, 1.0); elbow(-0.3, 1.0, 0.15) }
    key(0.0) { hand(0.7, 0.09, 1.62); lean = 2.0 }
    key(0.36, until = 0.46) { hand(0.2, 0.3, 1.74); lean = -7.0; bend = -6.0 }
    backToStart(0.94)
}

private val KABEL_CURL = Exercise("kabel_curl", "Bizepscurl am Kabel") {
    station(Equipment.KABELZUG, x = 1.1, y = CableStation.Y + 0.1, yaw = 180.0)
    entry = Stand(1.1, CableStation.Y + 0.22, 180.0)
    seconds = 2.1
    hold = Hold.ROPE
    pulleyHeights = doubleArrayOf(0.35, 1.4)
    usesRightPulley = false
    base(STANDING) { foot(0.0, 0.15, 0.0); lean = -4.0; elbow(-1.0, 0.15, -0.4); grip(0.0, 0.0, 1.0) }
    key(0.0) { hand(0.22, 0.09, 0.9) }
    key(0.38, until = 0.46) { hand(0.3, 0.09, 1.48); bend = -4.0 }
    backToStart(0.94)
}

private val KABEL_RUDERN = Exercise("kabel_rudern", "Rudern am Kabel") {
    station(Equipment.KABELZUG, x = 1.6, y = CableStation.Y + 0.1, yaw = 180.0)
    entry = Stand(1.6, CableStation.Y + 0.22, 180.0)
    seconds = 2.1
    hold = Hold.ROPE
    pulleyHeights = doubleArrayOf(1.05, 1.4)
    usesRightPulley = false
    base(STANDING) { foot(0.04, 0.19, 0.0); knee(1.0, 0.3, 0.0); hips(-0.14, 0.84); elbow(-1.0, 0.35, -0.1); grip(0.0, 0.0, 1.0) }
    key(0.0) { hand(0.62, 0.09, 1.18); lean = 16.0; head = 4.0; bend = 4.0 }
    key(0.38, until = 0.46) { hand(0.1, 0.2, 1.1); lean = 0.0; bend = -6.0 }
    backToStart(0.94)
}

private val HOLZHACKER = Exercise("holzhacker", "Holzhacker am Kabel") {
    station(Equipment.KABELZUG, x = 1.35, y = CableStation.Y + 0.06, yaw = 90.0)
    entry = Stand(1.35, CableStation.Y + 0.24, 90.0)
    seconds = 2.6
    hold = Hold.ROPE
    pulleyHeights = doubleArrayOf(2.1, 1.4)
    usesRightPulley = false
    base(STANDING) { foot(0.0, 0.25, 0.0); toes = 14.0; knee(1.0, 0.4, 0.0); grip(0.0, 0.0, 1.0) }
    val chop = Track(1, 0.0, 0.0, 0.36, 1.0, 0.46, 1.0, 0.94, 0.0, 1.0, 0.0)
    move { phase ->
        val k = chop.at(phase)
        val x = 0.28 + 0.2 * sin(PI * k)
        val y = mix(0.4, -0.38, k)
        val z = mix(1.8, 0.82, k)
        hips(-0.05 * k, 0.955 - 0.09 * k)
        hipsSide = mix(0.05, -0.05, k)
        lean = 4 + 14 * k
        twist = mix(34.0, -34.0, k)
        head = 4 + 4 * k
        elbow(-0.2, 0.6, -0.8)
        onLeft { hand(x, y + 0.05, z) }
        onRight { hand(x, -y + 0.05, z) }
    }
}

private val KABEL_SEITHEBEN = Exercise("kabel_seitheben", "Seitheben am Kabel") {
    station(Equipment.KABELZUG, x = 1.25, y = 0.56, yaw = 90.0)
    entry = Stand(1.25, 0.62, 90.0)
    seconds = 2.2
    hold = Hold.HANDLES
    pulleyHeights = doubleArrayOf(0.35, 1.4)
    usesRightPulley = false
    isCrossed = true
    base(STANDING)
    val lift = Track(1, 0.0, 0.0, 0.38, 1.0, 0.48, 1.0, 0.94, 0.0, 1.0, 0.0)
    move { phase ->
        val k = lift.at(phase)
        lean = 2.0
        grip(1.0, 0.0, 0.0)
        onLeft { hand(0.03, 0.27, 1.02); elbow(-0.5, 1.0, 0.0) }
        onRight { arm(mix(22.0, 10.0, k), mix(-10.0, 86.0, k), 12.0) }
    }
}

private val CROSSOVER = Exercise("crossover", "Crossover von unten") {
    station(Equipment.KABELZUG, x = 1.5, y = 1.22, yaw = 90.0)
    entry = Stand(1.5, 1.3, 90.0)
    seconds = 2.6
    hold = Hold.HANDLES
    pulleyHeights = doubleArrayOf(0.35, 0.35)
    base(STANDING) { foot(0.0, 0.15, 0.0); hips(0.0, 0.955); lean = 6.0; head = 2.0; elbow(-0.6, 0.8, -0.4); grip(0.0, 0.0, 1.0) }
    key(0.0) { hand(0.02, 0.56, 0.98); bend = -5.0 }
    key(0.4, until = 0.48) { hand(0.5, 0.09, 1.52); bend = 4.0 }
    backToStart(0.94)
}

internal val CABLE_EXERCISES: List<Exercise> = listOf(
    TRIZEPS_KABEL, KABEL_FLIEGENDE, FACEPULL, KABEL_CURL, KABEL_RUDERN, HOLZHACKER, KABEL_SEITHEBEN, CROSSOVER,
)
