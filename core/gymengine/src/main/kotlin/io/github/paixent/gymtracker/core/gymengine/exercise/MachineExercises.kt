package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.equipment.Bike
import io.github.paixent.gymtracker.core.gymengine.equipment.ChestPress
import io.github.paixent.gymtracker.core.gymengine.equipment.LegPress
import io.github.paixent.gymtracker.core.gymengine.equipment.Rower
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

// Übungen an Kraftmaschinen und Ausdauergeräten.

private val BRUSTPRESSE = Exercise("brustpresse", "Brustpresse") {
    station(Equipment.BRUSTPRESSE, x = 1.25, y = 1.0, support = 0.775)
    entry = Stand(1.55, 1.0, 0.0)
    seconds = 3.0
    handRail = HandRail { pose, side, out ->
        val angle = radians(mix(ChestPress.REST_ANGLE, ChestPress.PRESSED_ANGLE, pose.press))
        out.set(ChestPress.PIVOT_X + cos(angle) * ChestPress.ARM_LENGTH, 1 + 0.45 * side, ChestPress.PIVOT_Z + sin(angle) * ChestPress.ARM_LENGTH)
    }
    base {
        press = 0.0; hips(0.0, 0.775); lean = -9.0; head = 2.0; foot(0.3, 0.2, 0.0); knee(1.0, 0.15, 1.0); elbow(-0.35, 1.0, -0.45)
        grip(0.0, 1.0, 0.0)
    }
    mount(SITTING_DOWN)
    key(0.0) { press = 0.0; bend = 4.0 }
    key(0.34, until = 0.46) { press = 1.0; bend = -3.0 }
    backToStart(0.94)
}

private val LATZUG = Exercise("latzug", "Latzug") {
    station(Equipment.LATZUG, x = 1.27, y = 1.0, yaw = 180.0, support = 0.775)
    entry = Stand(1.34, 1.66, 180.0)
    seconds = 2.8
    hold = Hold.BAR
    base { hips(0.0, 0.775); foot(0.34, 0.13, 0.0); knee(1.0, 0.06, 1.0); elbow(-0.5, 0.8, -1.0); grip(0.0, 1.0, 0.0) }
    mount {
        hips(-0.02, 0.98); lean = 14.0; head = 0.0; foot(0.3, 0.12, 0.05); knee(1.0, 0.1, 0.6); hand(0.2, 0.4, 1.75)
        elbow(-0.2, 1.0, -0.4); grip(0.0, 1.0, 0.0)
    }
    key(0.0) { hand(0.15, 0.5, 2.03); lean = -4.0; head = -10.0; bend = 4.0 }
    key(0.36, until = 0.46) { hand(0.13, 0.5, 1.44); lean = -17.0; head = -14.0; bend = -8.0 }
    backToStart(0.94)
}

private val LATZUG_ENG = Exercise("latzug_eng", "Latzug mit engem Griff") {
    station(Equipment.LATZUG, x = 1.27, y = 1.0, yaw = 180.0, support = 0.775)
    entry = Stand(1.34, 1.66, 180.0)
    seconds = 2.8
    hold = Hold.BAR
    base { hips(0.0, 0.775); foot(0.34, 0.13, 0.0); knee(1.0, 0.06, 1.0); elbow(0.1, 0.3, -1.0); grip(0.0, 1.0, 0.0) }
    mount {
        hips(-0.02, 0.98); lean = 14.0; head = 0.0; foot(0.3, 0.12, 0.05); knee(1.0, 0.1, 0.6); hand(0.2, 0.4, 1.75)
        elbow(-0.2, 1.0, -0.4); grip(0.0, 1.0, 0.0)
    }
    key(0.0) { hand(0.15, 0.16, 2.05); lean = -3.0; head = -10.0; bend = 4.0 }
    key(0.36, until = 0.46) { hand(0.2, 0.16, 1.38); lean = -20.0; head = -12.0; bend = -8.0 }
    backToStart(0.94)
}

private val BEINPRESSE = Exercise("beinpresse", "Beinpresse") {
    station(Equipment.BEINPRESSE, x = 0.98, y = 1.0, support = 0.62)
    entry = Stand(0.7, 1.8, 90.0)
    seconds = 3.0
    base {
        inTheAir(); hips(0.0, 0.62); lean = -46.0; head = -22.0; pitch = -128.0; toes = 6.0; knee(-0.1, 0.3, 1.0)
        hand(-0.12, 0.34, 0.6); elbow(-1.0, 0.6, -0.1); grip(0.0, 0.0, 1.0)
    }
    mount {
        hips(-0.02, 0.8); lean = 10.0; head = 6.0; foot(0.42, 0.22, 0.3); knee(1.0, 0.3, 1.0); hand(0.0, 0.36, 0.72)
        elbow(-0.8, 0.7, 0.0)
    }
    move { phase ->
        val u = 0.5 - 0.5 * cos(2 * PI * phase)
        val way = -0.4 * u.pow(0.9) - 0.02
        val c = cos(LegPress.ANGLE)
        val s = sin(LegPress.ANGLE)
        val forward = LegPress.SLED_X + way * c - 0.98 - 0.165 * c
        val up = LegPress.SLED_Z + way * s - 0.165 * s
        foot(forward - 0.1 * s, 0.17, up + 0.1 * c - 0.1 - 0.02)
        bend = 6 * u
    }
}

private val LAUFBAND = Exercise("laufband", "Laufen auf dem Laufband") {
    station(Equipment.LAUFBAND, x = 1.78, y = 0.5, yaw = 180.0, z = 0.235)
    entry = Stand(1.78, 0.5, 180.0)
    seconds = 2 / 3.0
    stretchSeconds = 13.0
    rightOffset = 0.5
    isFlowing = true
    belt = 1.8
    base { lean = 12.0; head = 5.0; toes = 2.0; bend = 4.0; knee(1.0, 0.05, 0.2); elbow(-1.0, 0.3, -0.3) }
    key(0.0) { foot(0.3, 0.1, 0.02); pitch = -12.0; hips(0.0, 0.92); arm(-42.0, 10.0, 88.0); twist = -9.0 }
    key(0.17) { foot(0.02, 0.1, 0.0); pitch = 0.0; hips(0.0, 0.89); arm(-20.0, 9.0, 82.0); twist = -5.0 }
    key(0.36) { foot(-0.33, 0.1, 0.09); pitch = 42.0; hips(0.0, 0.95); arm(22.0, 8.0, 88.0); twist = 7.0 }
    key(0.52) { foot(-0.44, 0.1, 0.36); pitch = 78.0; hips(0.0, 0.92); arm(36.0, 6.0, 98.0); twist = 9.0 }
    key(0.68) { foot(-0.1, 0.1, 0.4); pitch = 48.0; hips(0.0, 0.89); arm(20.0, 8.0, 95.0); twist = 4.0 }
    key(0.86) { foot(0.32, 0.1, 0.2); pitch = 2.0; hips(0.0, 0.95); arm(-26.0, 10.0, 90.0); twist = -7.0 }
}

private val GEHEN = Exercise("gehen", "Gehen auf dem Laufband") {
    station(Equipment.LAUFBAND, x = 1.72, y = 0.5, yaw = 180.0, z = 0.235)
    entry = Stand(1.72, 0.5, 180.0)
    seconds = 1.12
    stretchSeconds = 13.0
    rightOffset = 0.5
    isFlowing = true
    belt = 0.84
    base { lean = 5.0; head = 2.0; toes = 4.0; bend = 3.0; knee(1.0, 0.05, 0.1); elbow(-1.0, 0.3, -0.3) }
    key(0.0) { foot(0.25, 0.09, 0.01); pitch = -15.0; hips(0.0, 0.935); arm(-20.0, 9.0, 18.0); twist = -7.0 }
    key(0.12) { foot(0.145, 0.09, 0.0); pitch = 0.0; hips(0.0, 0.945); arm(-15.0, 9.0, 18.0); twist = -5.0 }
    key(0.3) { foot(-0.01, 0.09, 0.0); pitch = 0.0; hips(0.0, 0.96); arm(0.0, 9.0, 22.0); twist = 0.0 }
    key(0.52) { foot(-0.19, 0.09, 0.04); pitch = 24.0; hips(0.0, 0.938); arm(22.0, 8.0, 34.0); twist = 7.0 }
    key(0.62) { foot(-0.24, 0.09, 0.11); pitch = 46.0; hips(0.0, 0.945); arm(20.0, 8.0, 32.0); twist = 5.0 }
    key(0.78) { foot(0.02, 0.09, 0.12); pitch = 20.0; hips(0.0, 0.96); arm(2.0, 9.0, 24.0); twist = 0.0 }
    key(0.92) { foot(0.24, 0.09, 0.06); pitch = -14.0; hips(0.0, 0.942); arm(-16.0, 9.0, 18.0); twist = -5.0 }
}

private val SPINNING = Exercise("spinning", "Spinning") {
    station(Equipment.SPINNING_RAD, x = Bike.SEAT_X, y = 0.5, support = 1.03)
    entry = Stand(0.62, 1.3, 0.0)
    otherEntry = Stand(0.62, -0.3, 0.0)
    seconds = 0.72
    stretchSeconds = 15.0
    rightOffset = 0.5
    base {
        inTheAir(); hips(0.0, 1.155); lean = 38.0; head = 14.0; bend = 12.0; toes = 0.0; hand(1.0, 0.255, 1.385); elbow(-0.3, 0.5, -1.0)
        grip(1.0, 0.0, 0.2); knee(1.0, 0.04, 0.4)
    }
    mount {
        hips(0.1, 1.22); lean = 26.0; head = 6.0; foot(0.2, 0.24, 0.55); knee(1.0, 0.5, 0.6); hand(0.72, 0.24, 1.36)
        elbow(-0.4, 0.7, -0.6); grip(1.0, 0.0, 0.0)
    }
    move { phase ->
        val a = -phase * 2 * PI
        turn = phase
        pitch = 14 - 12 * sin(a)
        foot(
            Bike.CRANK_X - Bike.SEAT_X + Bike.CRANK_RADIUS * cos(a) - 0.1,
            0.175,
            Bike.CRANK_Z + Bike.CRANK_RADIUS * sin(a) + 0.02,
        )
        twist = 0.0
        hipsSide = 0.012 * sin(2 * PI * phase)
    }
}

private val RUDERGERAET = Exercise("rudergeraet", "Rudern am Gerät") {
    station(Equipment.RUDERGERAET, x = Rower.SEAT_X, y = 0.5, yaw = 180.0, support = 0.57)
    entry = Stand(1.72, 1.32, 180.0)
    otherEntry = Stand(1.72, -0.32, 180.0)
    seconds = 2.0
    hold = Hold.BAR
    stretchSeconds = 16.0
    base { inTheAir(); foot(0.8, 0.17, 0.5); pitch = -38.0; toes = 0.0; knee(0.3, 0.16, 1.0); elbow(-0.8, 0.5, -0.3); grip(0.0, 1.0, 0.0) }
    mount {
        hips(0.1, 0.86); lean = 20.0; head = 6.0; foot(0.6, 0.16, 0.35); knee(1.0, 0.2, 1.0); hand(0.55, 0.18, 0.95)
        elbow(-0.5, 0.6, -0.5); grip(0.0, 1.0, 0.0)
    }
    key(0.0) { hips(0.4, 0.705); lean = 26.0; bend = 14.0; head = 6.0; hand(1.1, 0.15, 0.8) }
    key(0.2) { hips(0.08, 0.705); lean = 10.0; bend = 4.0; head = 2.0; hand(0.74, 0.15, 0.86) }
    key(0.36, until = 0.44) { hips(0.0, 0.705); lean = -20.0; bend = 2.0; head = -6.0; hand(0.02, 0.16, 0.98) }
    key(0.6) { hips(0.04, 0.705); lean = 18.0; bend = 10.0; head = 4.0; hand(0.8, 0.15, 0.82) }
    backToStart(0.94)
}

internal val MACHINE_EXERCISES: List<Exercise> = listOf(
    BRUSTPRESSE, LATZUG, LATZUG_ENG, BEINPRESSE, LAUFBAND, GEHEN, SPINNING, RUDERGERAET,
)
