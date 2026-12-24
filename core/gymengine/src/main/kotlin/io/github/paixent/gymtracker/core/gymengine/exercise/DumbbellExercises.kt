package io.github.paixent.gymtracker.core.gymengine.exercise

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

// Freie Übungen mit Kurzhanteln.

private val BIZEPSCURL = Exercise("bizepscurl", "Bizepscurl") {
    facing(yaw = 45.0)
    seconds = 2.0
    hold = Hold.DUMBBELLS
    base(STANDING) { grip(0.0, 1.0, 0.0) }
    key(0.0) { arm(3.0, 13.0, 8.0); grip(0.75, 1.0, 0.0) }
    key(0.14) { arm(6.0, 14.0, 48.0); grip(0.0, 1.0, 0.0) }
    key(0.38, until = 0.48) { arm(18.0, 15.0, 136.0); lean = -4.0; bend = -4.0; grip(0.0, 1.0, 0.0) }
    backToStart(0.94)
}

private val HAMMERCURL = Exercise("hammercurl", "Hammercurl") {
    facing(yaw = -42.0)
    seconds = 2.2
    hold = Hold.DUMBBELLS
    rightOffset = 0.5
    base(STANDING) { foot(0.0, 0.16, 0.0); hammerGrip() }
    key(0.0) { arm(-6.0, 9.0, 6.0); twist = -7.0 }
    key(0.1) { arm(-6.0, 9.0, 6.0); twist = -6.0 }
    key(0.44, until = 0.56) { arm(24.0, 7.0, 112.0); twist = 7.0 }
    backToStart(0.94)
}

private val SEITHEBEN = Exercise("seitheben", "Seitheben") {
    facing(yaw = 40.0)
    seconds = 2.0
    hold = Hold.DUMBBELLS
    base(STANDING) { lean = 4.0; grip(1.0, 0.0, 0.0) }
    key(0.0) { arm(4.0, 9.0, 8.0) }
    key(0.36, until = 0.46) { arm(8.0, 88.0, 14.0) }
    backToStart(0.92)
}

private val SCHULTERDRUECKEN = Exercise("schulterdruecken", "Schulterdrücken") {
    facing(yaw = 35.0)
    seconds = 2.0
    hold = Hold.DUMBBELLS
    base(STANDING) { grip(0.0, 1.0, 0.0); elbow(0.15, 1.0, -1.0) }
    key(0.0) { hand(0.05, 0.53, 1.7) }
    key(0.36, until = 0.46) { hand(0.02, 0.33, 2.27) }
    backToStart(0.92)
}

private val RUDERN = Exercise("rudern", "Rudern vorgebeugt") {
    facing(yaw = -30.0)
    seconds = 2.0
    hold = Hold.DUMBBELLS
    base(BENT_OVER) { elbow(-0.7, 0.3, 1.0); grip(1.0, 0.0, 0.0) }
    key(0.0) { hand(0.34, 0.36, 0.46) }
    key(0.34, until = 0.46) { hand(0.1, 0.37, 0.95) }
    backToStart(0.92)
}

private val GOBLET = Exercise("goblet", "Goblet-Kniebeuge") {
    facing(yaw = 30.0)
    seconds = 3.0
    hold = Hold.GOBLET
    handsOnChest()
    base(STANDING) {
        foot(0.0, 0.24, 0.0); toes = 24.0; knee(1.0, 0.6, 0.0); hand(0.29, 0.115, -0.1); elbow(0.1, 0.35, -1.0); grip(0.0, 0.0, 1.0)
    }
    key(0.0) { hips(0.0, 0.955); lean = 2.0; head = 0.0; bend = 0.0 }
    key(0.42, until = 0.5) { hips(-0.22, 0.47); lean = 24.0; head = 6.0; bend = -5.0 }
    backToStart(0.86)
}

private val FRONTHEBEN = Exercise("frontheben", "Frontheben") {
    facing(yaw = -35.0)
    seconds = 2.6
    hold = Hold.DUMBBELLS
    rightOffset = 0.5
    base(STANDING) { lean = -1.0; grip(0.0, 1.0, 0.0) }
    key(0.0) { arm(3.0, 8.0, 8.0) }
    key(0.24, until = 0.3) { arm(90.0, 4.0, 8.0) }
    key(0.54) { arm(3.0, 8.0, 8.0) }
    backToStart(0.96)
}

private val REVERSE_FLY = Exercise("reverse_fly", "Reverse Flys") {
    facing(yaw = 40.0)
    seconds = 2.4
    hold = Hold.DUMBBELLS
    base(BENT_OVER) { elbow(-0.4, 0.5, 1.0); grip(1.0, 0.0, 0.0) }
    key(0.0) { hand(0.34, 0.16, 0.52) }
    key(0.36, until = 0.44) { hand(0.28, 0.91, 1.2) }
    backToStart(0.92)
}

private val ARNOLD = Exercise("arnold", "Arnold Press") {
    facing(yaw = 38.0)
    seconds = 2.8
    hold = Hold.DUMBBELLS
    base(STANDING) { grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.27, 0.15, 1.6); elbow(0.7, 0.1, -1.0); lean = -2.0 }
    key(0.18) { hand(0.14, 0.47, 1.74); elbow(0.3, 1.0, -1.0) }
    key(0.4, until = 0.48) { hand(0.02, 0.3, 2.27); elbow(0.15, 1.0, -1.0) }
    key(0.7) { hand(0.14, 0.47, 1.74); elbow(0.3, 1.0, -1.0) }
    backToStart(0.92)
}

private val TRIZEPS_KOPF = Exercise("trizeps_kopf", "Trizepsstrecken über Kopf") {
    facing(yaw = -48.0)
    seconds = 2.2
    hold = Hold.ONE_DUMBBELL
    weightDrop = -0.1
    base(STANDING) { lean = -3.0; grip(0.0, 0.0, 1.0); elbow(0.8, 0.25, 0.9) }
    key(0.0) { hand(-0.3, 0.075, 1.78); head = 4.0 }
    key(0.38, until = 0.46) { hand(-0.03, 0.075, 2.25); head = 0.0 }
    backToStart(0.92)
}

private val KICKBACK = Exercise("kickback", "Trizeps-Kickback") {
    facing(yaw = -34.0)
    seconds = 2.0
    hold = Hold.DUMBBELLS
    base(BENT_OVER) { grip(0.0, 0.0, 1.0) }
    key(0.0) { arm(-66.0, 6.0, 96.0) }
    key(0.36, until = 0.48) { arm(-72.0, 6.0, 8.0) }
    backToStart(0.92)
}

private val AUSFALLSCHRITT = Exercise("ausfallschritt", "Ausfallschritte") {
    facing(yaw = -30.0)
    seconds = 4.0
    hold = Hold.DUMBBELLS
    repetitions = 3
    base(STANDING) { arm(2.0, 13.0, 12.0); grip(1.0, -0.1, 0.0) }
    move(LUNGE)
}

private val RDL = Exercise("rdl", "Rumänisches Kreuzheben") {
    facing(yaw = -34.0)
    seconds = 2.8
    hold = Hold.DUMBBELLS
    base(STANDING) { foot(0.0, 0.14, 0.0); knee(1.0, 0.1, 0.0); grip(0.25, 1.0, 0.0) }
    key(0.0) { arm(12.0, 4.0, 6.0) }
    key(0.42, until = 0.48) { hips(-0.28, 0.9); lean = 76.0; head = 48.0; bend = -5.0; arm(-4.0, 6.0, 4.0) }
    backToStart(0.9)
}

private val WADENHEBEN = Exercise("wadenheben", "Wadenheben") {
    facing(yaw = -38.0)
    seconds = 1.8
    hold = Hold.DUMBBELLS
    base(STANDING) { foot(0.0, 0.13, 0.0); toes = 5.0; arm(2.0, 12.0, 10.0); grip(1.0, -0.1, 0.0) }
    key(0.0)
    key(0.36, until = 0.52) { hips(0.05, 1.055); foot(0.035, 0.13, 0.095); pitch = 36.0 }
    backToStart(0.94)
}

private val THRUSTER = Exercise("thruster", "Thruster") {
    facing(yaw = 32.0)
    seconds = 2.8
    hold = Hold.DUMBBELLS
    base(STANDING) { foot(0.0, 0.23, 0.0); toes = 18.0; knee(1.0, 0.5, 0.0); elbow(0.3, 0.8, -1.0); grip(1.0, 0.3, 0.0) }
    key(0.0) { hand(0.14, 0.32, 1.62) }
    key(0.34, until = 0.38) { hips(-0.24, 0.5); lean = 26.0; head = 6.0; bend = -5.0; hand(0.27, 0.32, 1.14) }
    key(0.58) { hand(0.12, 0.33, 1.7) }
    key(0.7, until = 0.76) { hand(0.02, 0.32, 2.27) }
    backToStart(0.96)
}

private val SUMO = Exercise("sumo", "Sumo-Kniebeuge") {
    facing(yaw = 36.0)
    seconds = 2.8
    hold = Hold.ONE_DUMBBELL
    weightDrop = -0.12
    base(STANDING) { foot(0.0, 0.33, 0.0); toes = 34.0; knee(0.7, 1.0, 0.0); elbow(-0.6, 0.8, 0.0); grip(0.0, 0.0, 1.0) }
    key(0.0) { hips(0.0, 0.925); hand(0.16, 0.075, 0.82); lean = 3.0 }
    key(0.42, until = 0.5) { hips(-0.1, 0.54); lean = 14.0; head = 4.0; bend = -4.0; hand(0.17, 0.075, 0.47) }
    backToStart(0.9)
}

private val AUFRECHT = Exercise("aufrecht", "Aufrechtes Rudern") {
    facing(yaw = 38.0)
    seconds = 2.2
    hold = Hold.DUMBBELLS
    base(STANDING) { elbow(-0.1, 1.0, 0.6); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.17, 0.15, 0.86) }
    key(0.38, until = 0.46) { hand(0.2, 0.2, 1.46); lean = -2.0 }
    backToStart(0.94)
}

private val KNIEBEUGE_KH = Exercise("kniebeuge_kh", "Kniebeuge mit Kurzhanteln") {
    facing(yaw = -26.0)
    seconds = 2.8
    hold = Hold.DUMBBELLS
    base(STANDING) { foot(0.0, 0.19, 0.0); toes = 16.0; knee(1.0, 0.35, 0.0); arm(2.0, 14.0, 10.0); grip(1.0, -0.1, 0.0) }
    key(0.0)
    key(0.42, until = 0.5) { hips(-0.26, 0.5); lean = 36.0; head = 14.0; bend = -6.0; arm(34.0, 16.0, 6.0) }
    backToStart(0.88)
}

private val AUSFALL_SEITE = Exercise("ausfall_seite", "Seitliche Ausfallschritte") {
    facing(yaw = 40.0)
    seconds = 4.4
    hold = Hold.GOBLET
    handsOnChest()
    repetitions = 3
    base(STANDING) {
        foot(0.0, 0.42, 0.0); toes = 16.0; knee(1.0, 0.5, 0.0); hand(0.29, 0.115, -0.1); elbow(0.1, 0.35, -1.0); grip(0.0, 0.0, 1.0)
    }
    move { phase ->
        val s = sin(2 * PI * phase)
        val a = abs(s).pow(1.5)
        hipsSide = 0.25 * sign(s) * a
        hips(-0.2 * a, 0.9 - 0.33 * a)
        lean = 3 + 22 * a
        head = 8 * a
        bend = -4 * a
    }
}

private val FARMERS = Exercise("farmers", "Farmer’s Walk") {
    facing(yaw = 0.0)
    seconds = 1.0
    hold = Hold.DUMBBELLS
    walks = 3
    base(STANDING) { arm(2.0, 13.0, 12.0); grip(1.0, -0.1, 0.0) }
    key(0.0)
    backToStart(0.5)
}

internal val DUMBBELL_EXERCISES: List<Exercise> = listOf(
    BIZEPSCURL, HAMMERCURL, SEITHEBEN, SCHULTERDRUECKEN, RUDERN, GOBLET, FRONTHEBEN, REVERSE_FLY, ARNOLD, TRIZEPS_KOPF, KICKBACK,
    AUSFALLSCHRITT, RDL, WADENHEBEN, THRUSTER, SUMO, AUFRECHT, KNIEBEUGE_KH, AUSFALL_SEITE, FARMERS,
)
