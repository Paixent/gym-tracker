package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment

// Übungen mit der Langhantel vom Boden.

internal val KREUZHEBEN = Exercise("kreuzheben", "Kreuzheben") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.1, 90.0)
    seconds = 3.2
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { foot(0.0, 0.15, 0.0); toes = 10.0; knee(1.0, 0.25, 0.0); elbow(-1.0, 0.2, 0.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { hips(-0.27, 0.56); lean = 50.0; head = 26.0; bend = -4.0; hand(0.2, 0.34, 0.42) }
    key(0.16) { hips(-0.24, 0.7); lean = 50.0; head = 24.0; bend = -4.0; hand(0.17, 0.34, 0.6) }
    key(0.4, until = 0.52) { hips(0.0, 0.965); lean = -3.0; head = 0.0; bend = -3.0; hand(0.13, 0.33, 0.835) }
    key(0.78) { hips(-0.24, 0.7); lean = 50.0; head = 24.0; bend = -4.0; hand(0.17, 0.34, 0.6) }
    backToStart(0.92)
}

private val RUDERN_LH = Exercise("rudern_lh", "Langhantelrudern") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 2.2
    hold = Hold.BAR
    isFromFloor = true
    base(BENT_OVER) { elbow(-0.7, 0.55, 1.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.3, 0.38, 0.48) }
    key(0.34, until = 0.44) { hand(0.1, 0.38, 0.93) }
    backToStart(0.92)
}

private val CURL_LH = Exercise("curl_lh", "Langhantelcurl") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 2.2
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { elbow(-0.9, 0.15, -0.6); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.15, 0.27, 0.87); lean = 2.0 }
    key(0.36, until = 0.46) { hand(0.3, 0.27, 1.52); lean = -6.0; bend = -5.0 }
    backToStart(0.94)
}

private val SCHULTER_LH = Exercise("schulter_lh", "Schulterdrücken mit Langhantel") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 2.4
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { elbow(0.35, 0.55, -1.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.2, 0.34, 1.62); lean = -5.0; head = -6.0 }
    key(0.36, until = 0.46) { hand(0.02, 0.34, 2.27); lean = 1.0; head = 2.0 }
    backToStart(0.92)
}

private val RDL_LH = Exercise("rdl_lh", "Rumänisches Kreuzheben (Langhantel)") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 2.8
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { foot(0.0, 0.14, 0.0); knee(1.0, 0.1, 0.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { arm(10.0, 9.0, 4.0) }
    key(0.42, until = 0.48) { hips(-0.27, 0.9); lean = 74.0; head = 46.0; bend = -5.0; arm(-5.0, 9.0, 4.0) }
    backToStart(0.9)
}

private val SUMO_LH = Exercise("sumo_lh", "Sumo-Kreuzheben") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 3.0
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { foot(0.0, 0.4, 0.0); toes = 40.0; knee(0.7, 1.0, 0.0); elbow(-1.0, 0.1, 0.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { hips(0.0, 0.885); lean = -2.0; hand(0.14, 0.16, 0.78) }
    key(0.4, until = 0.46) { hips(-0.16, 0.56); lean = 38.0; head = 20.0; bend = -4.0; hand(0.2, 0.16, 0.42) }
    backToStart(0.88)
}

private val FRONT_LH = Exercise("front_lh", "Frontkniebeuge") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 3.0
    hold = Hold.BAR
    handsOnChest()
    isFromFloor = true
    base(FRONT_RACKED)
    key(0.0) { hips(0.0, 0.955); lean = 1.0; head = 0.0; bend = 0.0 }
    key(0.42, until = 0.5) { hips(-0.2, 0.47); lean = 20.0; head = 0.0; bend = -6.0 }
    backToStart(0.86)
}

private val AUFRECHT_LH = Exercise("aufrecht_lh", "Aufrechtes Rudern (Langhantel)") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 2.2
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { elbow(-0.1, 1.0, 0.6); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.15, 0.17, 0.84) }
    key(0.38, until = 0.46) { hand(0.21, 0.17, 1.46); lean = -2.0 }
    backToStart(0.94)
}

private val THRUSTER_LH = Exercise("thruster_lh", "Thruster (Langhantel)") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 3.0
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { foot(0.0, 0.23, 0.0); toes = 18.0; knee(1.0, 0.45, 0.0); elbow(0.6, 0.5, -0.8); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.21, 0.34, 1.58) }
    key(0.34, until = 0.38) { hips(-0.24, 0.5); lean = 24.0; head = 4.0; bend = -5.0; hand(0.32, 0.34, 1.1) }
    key(0.58) { hand(0.21, 0.34, 1.66); head = -5.0 }
    key(0.7, until = 0.76) { hand(0.02, 0.34, 2.26) }
    backToStart(0.96)
}

private val TRIZEPS_LH = Exercise("trizeps_lh", "French Press im Stehen") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 2.4
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { elbow(0.8, 0.3, 0.9); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.02, 0.2, 2.24) }
    key(0.4, until = 0.48) { hand(-0.29, 0.2, 1.76); lean = -3.0; head = 5.0 }
    backToStart(0.88)
}

private val UMSETZEN = Exercise("umsetzen", "Umsetzen") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 4.0
    hold = Hold.BAR
    repetitions = 4
    isFromFloor = true
    base(STANDING) { foot(0.0, 0.16, 0.0); toes = 12.0; knee(1.0, 0.3, 0.0); elbow(-0.3, 0.8, 0.4); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.13, 0.33, 0.835) }
    key(0.16, until = 0.2) { hips(-0.27, 0.58); lean = 50.0; head = 26.0; bend = -4.0; hand(0.2, 0.33, 0.44) }
    key(0.34) { hips(-0.1, 0.9); lean = 24.0; head = 6.0; hand(0.16, 0.33, 0.86) }
    key(0.41) { hips(0.03, 1.02); lean = -7.0; foot(0.025, 0.16, 0.06); pitch = 24.0; hand(0.16, 0.33, 1.2); elbow(-0.1, 1.0, 0.6) }
    key(0.49) { hips(-0.14, 0.74); lean = 14.0; head = 0.0; foot(0.0, 0.2, 0.0); hand(0.24, 0.33, 1.32); elbow(0.9, 0.5, -0.2) }
    key(0.62, until = 0.74) { hand(0.21, 0.33, 1.57); elbow(0.9, 0.4, -0.4) }
    key(0.86) { hips(-0.03, 0.93); hand(0.24, 0.33, 1.18); elbow(-0.2, 1.0, 0.1) }
    backToStart(0.96)
}

private val PUSH_PRESS = Exercise("push_press", "Push Press") {
    station(Equipment.LANGHANTEL, x = 1.5, y = 0.3, yaw = 90.0)
    entry = Stand(1.5, 0.06, 90.0)
    seconds = 2.6
    hold = Hold.BAR
    isFromFloor = true
    base(STANDING) { foot(0.0, 0.19, 0.0); toes = 14.0; knee(1.0, 0.4, 0.0); elbow(0.6, 0.5, -0.9); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.21, 0.34, 1.58); head = -4.0 }
    key(0.18) { hips(-0.04, 0.8); lean = 4.0; hand(0.22, 0.34, 1.42); head = -4.0 }
    key(0.31) { hips(0.02, 1.03); foot(0.02, 0.19, 0.05); pitch = 18.0; hand(0.14, 0.34, 1.94); head = -6.0 }
    key(0.42, until = 0.56) { hand(0.02, 0.34, 2.27) }
    key(0.8) { hand(0.21, 0.34, 1.62); head = -5.0 }
    key(0.88) { hips(-0.02, 0.92); hand(0.21, 0.34, 1.52); head = -4.0 }
    backToStart(0.97)
}

internal val BARBELL_EXERCISES: List<Exercise> = listOf(
    KREUZHEBEN, RUDERN_LH, CURL_LH, SCHULTER_LH, RDL_LH, SUMO_LH, FRONT_LH, AUFRECHT_LH, THRUSTER_LH, TRIZEPS_LH, UMSETZEN,
    PUSH_PRESS,
)
