package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.equipment.JUMP_BOX_HEIGHT
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Übungen an der Sprungbox und mit der Kettlebell.

private val BOXSPRUNG = Exercise("boxsprung", "Boxsprung") {
    station(Equipment.SPRUNGBOX, x = 1.42, y = 0.5, yaw = 180.0)
    entry = Stand(1.42, 0.5, 180.0)
    seconds = 3.6
    repetitions = 5
    isFromAnySide = true
    base(STANDING) { foot(0.0, 0.15, 0.0); toes = 4.0; knee(1.0, 0.25, 0.2); elbow(-1.0, 0.3, -0.2) }
    key(0.0) { hips(0.0, 0.965); arm(4.0, 10.0, 14.0) }
    key(0.1) { hips(-0.2, 0.6); lean = 46.0; head = 22.0; bend = 6.0; arm(-34.0, 10.0, 20.0) }
    key(0.15) { hips(-0.18, 0.58); lean = 46.0; head = 22.0; bend = 6.0; arm(-18.0, 10.0, 22.0) }
    key(0.215) { hips(0.14, 1.12); lean = 14.0; head = 4.0; arm(44.0, 12.0, 40.0); foot(0.02, 0.15, 0.12); pitch = 38.0 }
    key(0.3) { inTheAir(); hips(0.6, 1.52); lean = 24.0; head = 10.0; arm(80.0, 14.0, 40.0); foot(0.62, 0.16, 0.92); pitch = 6.0 }
    key(0.365) {
        hips(0.76, JUMP_BOX_HEIGHT + 0.62); lean = 38.0; head = 16.0; arm(64.0, 14.0, 50.0); foot(0.92, 0.16, JUMP_BOX_HEIGHT)
        pitch = 0.0
    }
    key(0.4) { hips(0.76, JUMP_BOX_HEIGHT + 0.6); lean = 38.0; head = 16.0; arm(50.0, 14.0, 50.0); foot(0.92, 0.16, JUMP_BOX_HEIGHT) }
    key(0.52, until = 0.62) { hips(0.92, JUMP_BOX_HEIGHT + 0.965); lean = 2.0; arm(4.0, 10.0, 14.0); foot(0.92, 0.16, JUMP_BOX_HEIGHT) }
    key(0.7) { hips(0.78, JUMP_BOX_HEIGHT + 0.72); lean = 26.0; head = 14.0; arm(-20.0, 12.0, 30.0); foot(0.9, 0.16, JUMP_BOX_HEIGHT) }
    key(0.775) { inTheAir(); hips(0.32, 1.42); lean = 14.0; head = 12.0; arm(34.0, 16.0, 40.0); foot(0.4, 0.16, 0.66); pitch = 14.0 }
    key(0.85) { hips(-0.04, 0.74); lean = 32.0; head = 16.0; arm(20.0, 14.0, 40.0); foot(0.02, 0.15, 0.0) }
    key(0.88) { hips(-0.06, 0.7); lean = 34.0; head = 16.0; arm(10.0, 14.0, 40.0); foot(0.0, 0.15, 0.0) }
    backToStart(0.97)
}

private val STEPUP = Exercise("stepup", "Step-up") {
    station(Equipment.SPRUNGBOX, x = 1.28, y = 0.5, yaw = 180.0)
    entry = Stand(1.28, 0.5, 180.0)
    seconds = 2.6
    repetitions = 6
    isFromAnySide = true
    base(STANDING) { foot(0.0, 0.12, 0.0); toes = 4.0; knee(1.0, 0.15, 0.2); elbow(-1.0, 0.3, -0.2) }
    move(STEP_UP)
}

private val LIEGESTUETZ_BOX = Exercise("liegestuetz_box", "Liegestütz an der Box") {
    station(Equipment.SPRUNGBOX, x = 1.62, y = 0.5, yaw = 180.0)
    entry = Stand(1.42, 0.5, 180.0)
    seconds = 2.1
    isFromAnySide = true
    base {
        foot(-0.34, 0.11, 0.07); pitch = 48.0; toes = 0.0; knee(0.6, 0.05, -0.4); hand(0.82, 0.27, 0.63); elbow(-0.6, 0.9, 0.0)
        grip(0.3, 1.0, 0.0)
    }
    mount {
        hips(-0.02, 0.8); lean = 46.0; head = 20.0; foot(-0.1, 0.13, 0.0); hand(0.8, 0.26, 0.66); elbow(-0.5, 0.7, 0.0)
        grip(0.3, 1.0, 0.0)
    }
    key(0.0) { hips(0.2, 0.8); lean = 38.0; head = 26.0 }
    key(0.42, until = 0.48) { hips(0.335, 0.665); lean = 51.0; head = 36.0 }
    backToStart(0.88)
}

private val KB_SWING = Exercise("kb_swing", "Kettlebell-Swing") {
    facing(yaw = -28.0)
    seconds = 1.5
    hold = Hold.KETTLEBELL
    base(STANDING) { foot(0.0, 0.24, 0.0); toes = 14.0; knee(1.0, 0.35, 0.1); elbow(-0.4, 0.5, -0.5); grip(0.0, 1.0, 0.0) }
    key(0.0) { hips(-0.3, 0.74); lean = 66.0; head = 34.0; bend = -4.0; hand(-0.18, 0.04, 0.62) }
    key(0.08) { hips(-0.3, 0.74); lean = 66.0; head = 34.0; bend = -4.0; hand(-0.2, 0.04, 0.63) }
    key(0.28) { hips(-0.02, 0.955); lean = 4.0; head = 2.0; hand(0.52, 0.04, 1.1) }
    key(0.46) { hips(0.03, 0.965); lean = -5.0; head = 0.0; bend = -3.0; hand(0.72, 0.04, 1.52) }
    key(0.54) { hips(0.03, 0.965); lean = -5.0; head = 0.0; bend = -3.0; hand(0.72, 0.04, 1.53) }
    key(0.76) { hips(-0.04, 0.95); lean = 12.0; head = 6.0; hand(0.5, 0.04, 1.02) }
}

private val KB_GOBLET = Exercise("kb_goblet", "Kettlebell-Kniebeuge") {
    facing(yaw = 34.0)
    seconds = 3.0
    hold = Hold.KETTLEBELL_GOBLET
    handsOnChest()
    base(STANDING) {
        foot(0.0, 0.24, 0.0); toes = 24.0; knee(1.0, 0.6, 0.0); hand(0.27, 0.1, -0.06); elbow(0.1, 0.5, -1.0); grip(0.0, 0.3, 1.0)
    }
    key(0.0) { hips(0.0, 0.955); lean = 2.0 }
    key(0.42, until = 0.5) { hips(-0.22, 0.47); lean = 24.0; head = 6.0; bend = -5.0 }
    backToStart(0.86)
}

private val KB_HEBEN = Exercise("kb_heben", "Kettlebell-Kreuzheben") {
    facing(yaw = -30.0)
    seconds = 2.8
    hold = Hold.KETTLEBELL
    base(STANDING) { foot(0.0, 0.22, 0.0); toes = 16.0; knee(1.0, 0.4, 0.0); elbow(-0.5, 0.5, 0.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.15, 0.04, 0.86); lean = 1.0 }
    key(0.42, until = 0.48) { hips(-0.27, 0.62); lean = 54.0; head = 28.0; bend = -4.0; hand(0.14, 0.04, 0.47) }
    backToStart(0.9)
}

private val KB_PRESS = Exercise("kb_press", "Kettlebell-Drücken") {
    facing(yaw = 30.0)
    seconds = 2.6
    hold = Hold.KETTLEBELL_ONE_HAND
    kettlebellAxis = JointDirection { joints, out ->
        val t = joints.torso
        val k = ((joints.right.wrist.z - t.shoulders.z) / 0.5).coerceIn(0.0, 1.0)
        out.set(0.0, 0.0, 0.85 - 0.4 * k)
        out.along(out, t.chestSide, 0.75 - 0.4 * k)
        out.along(out, t.forward, 0.8 * k)
    }
    base(STANDING) { foot(0.0, 0.19, 0.0) }
    val press = Track(1, 0.0, 0.0, 0.38, 1.0, 0.5, 1.0, 0.9, 0.0, 1.0, 0.0)
    move { phase ->
        val k = press.at(phase)
        lean = -2 * k
        twist = 4 * k
        onLeft { arm(-4.0, 18 + 10 * k, 14.0) }
        onRight {
            hand(mix(0.17, 0.02, k), mix(0.27, 0.28, k) + 0.06 * sin(PI * k), mix(1.5, 2.25, k))
            elbow(0.3 * (1 - k), 0.3 + 0.7 * k, -1.0)
            grip(mix(1.0, 0.0, k), mix(0.15, 1.0, k), 0.0)
        }
    }
}

private val KB_RUDERN = Exercise("kb_rudern", "Kettlebell-Rudern") {
    facing(yaw = 50.0)
    seconds = 2.0
    hold = Hold.KETTLEBELL_ONE_HAND
    base(BENT_OVER) { foot(0.0, 0.16, 0.0) }
    val pull = Track(1, 0.0, 0.0, 0.36, 1.0, 0.46, 1.0, 0.92, 0.0, 1.0, 0.0)
    move { phase ->
        val k = pull.at(phase)
        twist = 6 - 14 * k
        onLeft { foot(0.2, 0.15, 0.0); hand(0.2, 0.16, 0.64); elbow(-0.6, 0.8, 0.2); grip(0.0, 1.0, 0.0) }
        onRight {
            foot(-0.22, 0.15, 0.02)
            pitch = 14.0
            hand(mix(0.32, 0.04, k), mix(0.22, 0.3, k), mix(0.6, 0.98, k))
            elbow(-0.6, 0.25, 1.0)
            grip(1.0, 0.0, 0.0)
        }
    }
}

private val KB_HALO = Exercise("kb_halo", "Kettlebell-Halo") {
    facing(yaw = 38.0)
    seconds = 3.0
    hold = Hold.KETTLEBELL
    repetitions = 4
    kettlebellAxis = JointDirection { _, out -> out.set(0.0, 0.0, 1.0) }
    base(STANDING) { foot(0.0, 0.18, 0.0) }
    move { phase ->
        val a = 2 * PI * phase
        val c = cos(a)
        val s = sin(a)
        val x = 0.33 * c - 0.01
        val y = 0.3 * s
        val z = 1.56 + 0.1 * (1 - c) + 0.04 * abs(s)
        lean = 1 - 3 * (1 - c)
        bend = -2 + 2 * c
        elbow(if (c < 0) 0.5 else 0.1, 1.0, -0.4 - 0.6 * c)
        grip(0.0, 1.0, 0.0)
        onLeft { hand(x, y + 0.045, z) }
        onRight { hand(x, -y + 0.045, z) }
    }
}

internal val BOX_AND_KETTLEBELL_EXERCISES: List<Exercise> = listOf(
    BOXSPRUNG, STEPUP, LIEGESTUETZ_BOX, KB_SWING, KB_GOBLET, KB_HEBEN, KB_PRESS, KB_RUDERN, KB_HALO,
)
