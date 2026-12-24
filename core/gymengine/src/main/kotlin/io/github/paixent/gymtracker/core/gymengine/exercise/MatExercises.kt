package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

// Übungen auf der Matte.

private val CRUNCH = Exercise("crunch", "Crunch") {
    station(Equipment.MATTE, x = 1.3, y = 0.5, support = 0.16)
    entry = Stand(1.42, 0.5, 0.0)
    seconds = 2.0
    base { hips(0.0, 0.165); foot(0.46, 0.14, 0.035); knee(0.3, 0.2, 1.0); elbow(0.2, 1.0, 0.5); grip(0.0, 0.0, 1.0) }
    mount {
        hips(-0.1, 0.42); lean = 44.0; head = 20.0; bend = 12.0; foot(0.46, 0.14, 0.0); knee(0.6, 0.3, 1.0); hand(-0.3, 0.34, 0.16)
        elbow(-1.0, 0.4, 0.2)
    }
    mount {
        hips(0.0, 0.16); lean = 20.0; head = 14.0; foot(0.46, 0.14, 0.0); knee(0.4, 0.3, 1.0); hand(-0.3, 0.36, 0.14)
        elbow(-1.0, 0.4, 0.4)
    }
    key(0.0) { lean = -86.0; head = -80.0; hand(-0.72, 0.22, 0.3); bend = 0.0 }
    key(0.4, until = 0.5) { lean = -58.0; head = -36.0; hand(-0.6, 0.22, 0.55); bend = 34.0 }
    backToStart(0.92)
}

private val LIEGESTUETZ = Exercise("liegestuetz", "Liegestütz") {
    station(Equipment.MATTE, x = 1.02, y = 0.5, yaw = 180.0)
    entry = Stand(1.5, 0.5, 180.0)
    seconds = 2.2
    base { foot(-0.93, 0.1, 0.06); pitch = 62.0; toes = 0.0; knee(0.2, 0.05, -1.0); elbow(-0.7, 0.8, 0.2); grip(1.0, 0.2, 0.0) }
    mount {
        hips(-0.22, 0.62); lean = 100.0; head = 60.0; bend = 20.0; foot(-0.45, 0.11, 0.0); knee(1.0, 0.1, -0.2); hand(0.46, 0.3, 0.1)
        elbow(-0.6, 1.0, 0.3)
    }
    key(0.0) { hips(-0.13, 0.5); lean = 73.0; head = 52.0; hand(0.44, 0.33, 0.09) }
    key(0.42, until = 0.48) { hips(-0.1, 0.235); lean = 86.0; head = 64.0; hand(0.44, 0.33, 0.09) }
    backToStart(0.88)
}

private val PLANK = Exercise("plank", "Unterarmstütz") {
    station(Equipment.MATTE, x = 1.02, y = 0.5, yaw = 180.0)
    entry = Stand(1.5, 0.5, 180.0)
    seconds = 3.2
    stretchSeconds = 11.0
    base {
        foot(-0.93, 0.1, 0.06); pitch = 62.0; toes = 0.0; knee(0.2, 0.05, -1.0); elbow(-0.4, 0.1, -1.0); hand(0.74, 0.2, 0.09)
        grip(0.0, 0.4, 1.0)
    }
    mount {
        hips(-0.22, 0.6); lean = 100.0; head = 60.0; bend = 20.0; foot(-0.45, 0.11, 0.0); knee(1.0, 0.1, -0.2); hand(0.46, 0.24, 0.1)
        elbow(-0.6, 1.0, 0.3)
    }
    key(0.0) { hips(-0.12, 0.345); lean = 84.0; head = 64.0; bend = 3.0 }
    key(0.5) { hips(-0.12, 0.37); lean = 82.0; head = 62.0; bend = 6.0 }
}

private val BRUECKE = Exercise("bruecke", "Beckenheben") {
    station(Equipment.MATTE, x = 1.3, y = 0.5, support = 0.16)
    entry = Stand(1.42, 0.5, 0.0)
    seconds = 2.2
    base { foot(0.44, 0.14, 0.035); knee(0.3, 0.2, 1.0); hand(-0.1, 0.32, 0.12); elbow(-0.6, 1.0, 0.3); grip(1.0, 0.0, 0.0) }
    mount {
        hips(-0.1, 0.42); lean = 44.0; head = 20.0; bend = 12.0; foot(0.46, 0.14, 0.0); knee(0.6, 0.3, 1.0); hand(-0.3, 0.34, 0.16)
        elbow(-1.0, 0.4, 0.2)
    }
    mount {
        hips(0.0, 0.16); lean = 20.0; head = 14.0; foot(0.46, 0.14, 0.0); knee(0.4, 0.3, 1.0); hand(-0.3, 0.36, 0.14)
        elbow(-1.0, 0.4, 0.4)
    }
    key(0.0) { hips(0.0, 0.165); lean = -89.0; head = -82.0 }
    key(0.38, until = 0.5) { hips(0.02, 0.47); lean = -121.0; head = -84.0; bend = -4.0 }
    backToStart(0.92)
}

private val RUSSIAN_TWIST = Exercise("russian_twist", "Russian Twist") {
    station(Equipment.MATTE, x = 1.02, y = 0.5, support = 0.16)
    entry = Stand(1.3, 0.5, 0.0)
    seconds = 1.9
    repetitions = 8
    base { inTheAir(); hips(0.0, 0.165); foot(0.56, 0.08, 0.3); pitch = -14.0; toes = 0.0; knee(0.3, 0.1, 1.0); grip(0.0, 0.0, 1.0) }
    mount {
        hips(-0.1, 0.42); lean = 44.0; head = 20.0; bend = 12.0; foot(0.46, 0.14, 0.0); knee(0.6, 0.3, 1.0); hand(-0.3, 0.34, 0.16)
        elbow(-1.0, 0.4, 0.2)
    }
    move { phase ->
        val s = sin(2 * PI * phase)
        val t = sign(s) * abs(s).pow(0.7)
        val x = 0.2 - 0.1 * abs(t)
        val y = 0.36 * t
        val z = 0.52 - 0.22 * abs(t)
        lean = -36.0
        head = -12.0
        bend = 10.0
        twist = 40 * t
        elbow(-0.2, 1.0, -0.3)
        onLeft { hand(x, y + 0.04, z) }
        onRight { hand(x, -y + 0.04, z) }
    }
}

private val BEINHEBEN = Exercise("beinheben", "Beinheben") {
    station(Equipment.MATTE, x = 1.1, y = 0.5, support = 0.16)
    entry = Stand(1.42, 0.5, 0.0)
    seconds = 2.8
    base {
        inTheAir(); hips(0.0, 0.165); lean = -89.0; head = -76.0; toes = 0.0; knee(0.2, 0.1, 1.0); hand(-0.08, 0.3, 0.12)
        elbow(-0.6, 1.0, 0.3); grip(1.0, 0.0, 0.0)
    }
    mount {
        hips(-0.1, 0.42); lean = 44.0; head = 20.0; bend = 12.0; foot(0.46, 0.14, 0.0); knee(0.6, 0.3, 1.0); hand(-0.3, 0.34, 0.16)
        elbow(-1.0, 0.4, 0.2)
    }
    mount {
        hips(0.0, 0.16); lean = 20.0; head = 14.0; foot(0.46, 0.14, 0.0); knee(0.4, 0.3, 1.0); hand(-0.3, 0.36, 0.14)
        elbow(-1.0, 0.4, 0.4)
    }
    move { phase ->
        val degrees = 8 + 74 * (0.5 - 0.5 * cos(2 * PI * phase))
        val a = radians(degrees)
        foot(0.79 * cos(a), 0.075, 0.165 + 0.79 * sin(a))
        pitch = -62 - degrees
    }
}

private val BERGSTEIGER = Exercise("bergsteiger", "Mountain Climbers") {
    station(Equipment.MATTE, x = 1.02, y = 0.5, yaw = 180.0)
    entry = Stand(1.5, 0.5, 180.0)
    seconds = 0.84
    stretchSeconds = 11.0
    rightOffset = 0.5
    isFlowing = true
    base {
        inTheAir(); hips(-0.13, 0.53); lean = 72.0; head = 52.0; toes = 0.0; knee(1.0, 0.1, -0.2); elbow(-0.7, 0.8, 0.2)
        hand(0.44, 0.3, 0.09); grip(1.0, 0.2, 0.0)
    }
    mount {
        hips(-0.22, 0.62); lean = 100.0; head = 60.0; bend = 20.0; foot(-0.45, 0.11, 0.0); knee(1.0, 0.1, -0.2); hand(0.46, 0.3, 0.1)
        elbow(-0.6, 1.0, 0.3)
    }
    key(0.0) { foot(-0.93, 0.1, 0.06); pitch = 62.0 }
    key(0.22) { foot(-0.52, 0.11, 0.16); pitch = 70.0 }
    key(0.42) { foot(-0.08, 0.12, 0.12); pitch = 48.0 }
    key(0.56) { foot(-0.08, 0.12, 0.1); pitch = 44.0 }
    key(0.8) { foot(-0.6, 0.11, 0.15); pitch = 72.0 }
}

private val SUPERMAN = Exercise("superman", "Superman") {
    station(Equipment.MATTE, x = 0.98, y = 0.5, yaw = 180.0, support = 0.15)
    entry = Stand(1.5, 0.5, 180.0)
    seconds = 2.6
    base { inTheAir(); hips(0.0, 0.155); toes = 0.0; knee(0.0, 0.1, -1.0); elbow(-0.1, 1.0, 0.4); grip(0.0, 1.0, 0.0) }
    mount {
        hips(-0.22, 0.62); lean = 100.0; head = 60.0; bend = 20.0; foot(-0.45, 0.11, 0.0); knee(1.0, 0.1, -0.2); hand(0.46, 0.3, 0.1)
        elbow(-0.6, 1.0, 0.3)
    }
    key(0.0) { lean = 88.0; head = 78.0; hand(1.25, 0.24, 0.1); foot(-0.86, 0.1, 0.12); pitch = 100.0 }
    key(0.36, until = 0.54) { lean = 80.0; head = 62.0; bend = -22.0; hand(1.22, 0.24, 0.4); foot(-0.82, 0.11, 0.36); pitch = 114.0 }
    backToStart(0.92)
}

internal val MAT_EXERCISES: List<Exercise> = listOf(
    CRUNCH, LIEGESTUETZ, PLANK, BRUECKE, RUSSIAN_TWIST, BEINHEBEN, BERGSTEIGER, SUPERMAN,
)
