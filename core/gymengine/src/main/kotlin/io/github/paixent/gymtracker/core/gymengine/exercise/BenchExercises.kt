package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import kotlin.math.PI
import kotlin.math.cos

// Übungen an der Flachbank.

private val BANKDRUECKEN_KH = Exercise("bankdruecken_kh", "Bankdrücken mit Kurzhanteln") {
    station(Equipment.FLACHBANK, x = 1.52, y = 1.0, support = 0.775)
    entry = Stand(2.16, 1.0, 0.0)
    seconds = 3.0
    hold = Hold.DUMBBELLS
    base {
        hips(0.0, 0.775); lean = -90.0; head = -88.0; foot(0.36, 0.4, 0.0); toes = 12.0; knee(0.6, 0.9, 1.0); elbow(0.3, 1.0, -0.6)
        grip(0.0, 1.0, 0.0)
    }
    mount(ON_THE_BENCH_EDGE)
    mount(ON_THE_BENCH_EDGE)
    key(0.0) { hand(-0.5, 0.5, 0.95) }
    key(0.36, until = 0.46) { hand(-0.58, 0.25, 1.49) }
    backToStart(0.92)
}

private val BANKDRUECKEN = Exercise("bankdruecken", "Bankdrücken") {
    station(Equipment.FLACHBANK, x = 1.52, y = 1.0, support = 0.775)
    entry = Stand(2.16, 1.0, 0.0)
    seconds = 3.0
    hold = Hold.BAR
    needsBar = true
    unrackAt = frame
    base {
        hips(0.0, 0.775); lean = -90.0; head = -88.0; foot(0.36, 0.4, 0.0); toes = 12.0; knee(0.6, 0.9, 1.0); elbow(0.3, 1.0, -0.6)
        grip(0.0, 1.0, 0.0)
    }
    mount(ON_THE_BENCH_EDGE)
    mount(ON_THE_BENCH_EDGE)
    key(0.0) { hand(-0.6, 0.42, 1.47); bend = 0.0 }
    key(0.4, until = 0.48) { hand(-0.46, 0.42, 0.99); bend = -8.0 }
    backToStart(0.88)
}

private val FLIEGENDE = Exercise("fliegende", "Fliegende auf der Bank") {
    station(Equipment.FLACHBANK, x = 1.52, y = 1.0, support = 0.775)
    entry = Stand(2.16, 1.0, 0.0)
    seconds = 3.2
    hold = Hold.DUMBBELLS
    base {
        hips(0.0, 0.775); lean = -90.0; head = -88.0; foot(0.36, 0.4, 0.0); toes = 12.0; knee(0.6, 0.9, 1.0); elbow(0.1, 1.0, -0.9)
        grip(1.0, 0.0, 0.0)
    }
    mount(ON_THE_BENCH_EDGE)
    mount(ON_THE_BENCH_EDGE)
    key(0.0) { hand(-0.56, 0.13, 1.47) }
    key(0.42, until = 0.48) { hand(-0.52, 0.8, 0.98) }
    backToStart(0.9)
}

private val PULLOVER = Exercise("pullover", "Überzüge auf der Bank") {
    station(Equipment.FLACHBANK, x = 1.52, y = 1.0, support = 0.775)
    entry = Stand(2.16, 1.0, 0.0)
    seconds = 3.0
    hold = Hold.ONE_DUMBBELL
    weightDrop = -0.1
    weightAxis = JointDirection { joints, out -> joints.handsCenter(out).difference(out, joints.torso.shoulders).normalize() }
    base {
        hips(0.0, 0.775); lean = -90.0; head = -88.0; foot(0.36, 0.4, 0.0); toes = 12.0; knee(0.6, 0.9, 1.0); elbow(-0.1, 0.8, 1.0)
        grip(1.0, 0.0, 0.0)
    }
    mount(ON_THE_BENCH_EDGE)
    mount(ON_THE_BENCH_EDGE)
    key(0.0) { hand(-0.52, 0.075, 1.45); grip(1.0, 0.0, 0.0) }
    key(0.42, until = 0.48) { hand(-1.16, 0.075, 1.08); grip(0.4, 0.0, 1.0) }
    backToStart(0.9)
}

private val CURL_SITZEND = Exercise("curl_sitzend", "Curls im Sitzen") {
    station(Equipment.FLACHBANK, x = 1.52, y = 1.0, support = 0.775)
    entry = Stand(2.16, 1.0, 0.0)
    seconds = 2.4
    hold = Hold.DUMBBELLS
    rightOffset = 0.5
    base(SEATED) { grip(0.3, 1.0, 0.0) }
    key(0.0, until = 0.1) { arm(-2.0, 20.0, 8.0); twist = -5.0 }
    key(0.42, until = 0.54) { arm(20.0, 14.0, 128.0); twist = 5.0 }
    backToStart(0.92)
}

private val SCHULTER_SITZEND = Exercise("schulter_sitzend", "Schulterdrücken im Sitzen") {
    station(Equipment.FLACHBANK, x = 1.52, y = 1.0, support = 0.775)
    entry = Stand(2.16, 1.0, 0.0)
    seconds = 2.2
    hold = Hold.DUMBBELLS
    base(SEATED) { elbow(0.15, 1.0, -1.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { hand(0.24, 0.53, 1.49) }
    key(0.38, until = 0.46) { hand(0.2, 0.33, 2.07) }
    backToStart(0.92)
}

private val DIPS = Exercise("dips", "Dips an der Bank") {
    station(Equipment.FLACHBANK, x = 1.18, y = 1.26, yaw = 90.0)
    entry = Stand(1.18, 1.62, 90.0)
    seconds = 2.0
    base {
        foot(0.74, 0.12, 0.02); pitch = -22.0; toes = 4.0; knee(0.3, 0.1, 1.0); hand(-0.06, 0.28, 0.685); elbow(-1.0, 0.25, 0.0)
        grip(0.0, 1.0, 0.0)
    }
    mount {
        hips(0.24, 0.74); lean = 14.0; head = 4.0; foot(0.52, 0.13, 0.0); hand(-0.03, 0.29, 0.7); elbow(-1.0, 0.3, 0.0)
        grip(0.0, 1.0, 0.0)
    }
    key(0.0) { hips(0.17, 0.79); lean = -4.0; head = 0.0 }
    key(0.42, until = 0.48) { hips(0.19, 0.47); lean = 3.0; head = 0.0 }
    backToStart(0.9)
}

private val BULGARISCH = Exercise("bulgarisch", "Bulgarische Kniebeuge") {
    station(Equipment.FLACHBANK, x = 2.44, y = 1.0)
    entry = Stand(2.44, 1.0, 0.0)
    seconds = 2.8
    hold = Hold.DUMBBELLS
    base { arm(2.0, 13.0, 10.0); grip(1.0, -0.1, 0.0); toes = 4.0 }
    move { phase ->
        val u = 0.5 - 0.5 * cos(2 * PI * phase)
        hips(-0.05 - 0.13 * u, 0.945 - 0.36 * u)
        lean = 4 + 16 * u
        head = 6 * u
        onLeft { foot(0.14, 0.12, 0.0); knee(1.0, 0.2, 0.0) }
        onRight { foot(-0.7, 0.11, 0.735); pitch = 96.0; toes = 0.0; knee(0.4, 0.1, -1.0) }
    }
}

internal val BENCH_EXERCISES: List<Exercise> = listOf(
    BANKDRUECKEN_KH, BANKDRUECKEN, FLIEGENDE, PULLOVER, CURL_SITZEND, SCHULTER_SITZEND, DIPS, BULGARISCH,
)
