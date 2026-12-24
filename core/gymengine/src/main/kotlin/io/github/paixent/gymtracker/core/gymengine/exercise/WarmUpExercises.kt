package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Trinkpause und Aufwärmen ohne Gerät.

private val TRINKEN = Exercise("trinken", "Trinkpause") {
    station(Equipment.WASSERSPENDER, x = 0.5, y = 1.22, yaw = -90.0)
    entry = Stand(0.5, 1.22, -90.0)
    seconds = 7.0
    hold = Hold.CUP
    repetitions = 1
    isBreak = true
    base(STANDING) { foot(0.0, 0.13, 0.0) }
    move(DRINKING)
}

private val HAMPELMANN = Exercise("hampelmann", "Hampelmann") {
    facing(yaw = 45.0)
    seconds = 1.0
    repetitions = 14
    isWarmUp = true
    base(STANDING) { knee(1.0, 0.2, 0.1) }
    move { phase ->
        val u = 0.5 - 0.5 * cos(2 * PI * phase)
        val hop = abs(sin(2 * PI * phase))
        hips(0.0, 0.925 + 0.06 * hop - 0.03 * u)
        foot(0.0, 0.1 + 0.26 * u, 0.055 * hop)
        pitch = 24 * hop
        arm(2.0, 12 + 150 * u, 14 + 10 * hop)
        toes = 8 + 6 * u
    }
}

private val ARMKREISEN = Exercise("armkreisen", "Armkreisen") {
    facing(yaw = 40.0)
    seconds = 1.4
    repetitions = 7
    isWarmUp = true
    base(STANDING)
    move { phase ->
        val a = 2 * PI * phase
        hand(0.34 * sin(a), 0.92, 1.62 + 0.22 * cos(a))
        elbow(-0.6, 0.1, -1.0)
        bend = 3 * sin(a)
    }
}

private val DEHNEN = Exercise("dehnen", "Dehnen") {
    facing(yaw = -35.0)
    seconds = 5.0
    repetitions = 2
    isWarmUp = true
    base(STANDING) { foot(0.0, 0.13, 0.0) }
    key(0.0) { hand(0.16, 0.34, 0.86) }
    key(0.2, until = 0.3) { hand(0.05, 0.12, 2.24); lean = -7.0; head = -16.0; bend = -10.0 }
    key(0.58) { hand(0.42, 0.12, 0.24); hips(-0.2, 0.93); lean = 104.0; head = 92.0; bend = 34.0 }
    key(0.76) { hand(0.42, 0.12, 0.18); hips(-0.2, 0.93); lean = 108.0; head = 96.0; bend = 36.0 }
    backToStart(0.96)
}

private val KNIEBEUGE_FREI = Exercise("kniebeuge_frei", "Kniebeuge ohne Gewicht") {
    facing(yaw = 36.0)
    seconds = 2.6
    repetitions = 6
    isWarmUp = true
    base(STANDING) { foot(0.0, 0.22, 0.0); toes = 20.0; knee(1.0, 0.45, 0.0); elbow(-0.3, 0.8, -0.6); grip(0.0, 1.0, 0.0) }
    key(0.0) { hips(0.0, 0.96); hand(0.22, 0.26, 0.92) }
    key(0.42, until = 0.5) { hips(-0.26, 0.5); lean = 34.0; head = 10.0; bend = -6.0; hand(0.62, 0.22, 1.1) }
    backToStart(0.9)
}

internal val WARM_UP_EXERCISES: List<Exercise> = listOf(
    TRINKEN, HAMPELMANN, ARMKREISEN, DEHNEN, KNIEBEUGE_FREI,
)
