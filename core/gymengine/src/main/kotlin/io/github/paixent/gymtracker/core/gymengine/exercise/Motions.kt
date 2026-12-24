package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.equipment.JUMP_BOX_HEIGHT
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.geometry.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Längere Bewegungen. Ihre Tabellen stehen fest daneben, damit in der Bildschleife nichts angelegt wird.

private val LUNGE_FOOT = Track(1, 0.0, 0.0, 0.03, 0.0, 0.27, 1.0, 0.64, 1.0, 0.9, 0.0, 1.0, 0.0)
private val LUNGE_DEPTH = Track(1, 0.0, 0.0, 0.1, 0.05, 0.42, 1.0, 0.48, 1.0, 0.8, 0.08, 0.94, 0.0, 1.0, 0.0)

/** Ausfallschritt nach hinten, erst mit dem linken Bein, dann mit dem rechten. */
internal val LUNGE = Motion { phase ->
    val half = phase * 2 % 1
    val back = LUNGE_FOOT.at(half)
    val depth = LUNGE_DEPTH.at(half)
    val lift = sin(PI * back) * 0.07
    hips(-0.3 * depth, 0.965 - 0.4 * depth)
    lean = 2 + 9 * depth
    head = 3 * depth
    foot(0.0, 0.13, 0.0)
    toes = 4.0
    if (phase < 0.5) onLeft { lungeBack(back, lift) } else onRight { lungeBack(back, lift) }
}

private fun PosePair.lungeBack(back: Double, lift: Double) {
    foot(-0.72 * back, 0.13, 0.115 * back + lift)
    pitch = 50 * back
    toes = 2.0
    knee(1.0, 0.05, -0.3)
}

private const val BOX = JUMP_BOX_HEIGHT

/** Mitte der Box vor der Ausgangsstellung. */
private const val BOX_AWAY = 0.74

private val STEP_LEFT_FOOT = Track(
    2, 0.0, 0.0, 0.0, 0.05, 0.0, 0.0, 0.13, 0.36, BOX + 0.1, 0.2, BOX_AWAY, BOX, 0.56, BOX_AWAY, BOX, 0.64, 0.36, BOX + 0.06,
    0.74, 0.0, 0.0, 1.0, 0.0, 0.0,
)
private val STEP_RIGHT_FOOT = Track(
    2, 0.0, 0.0, 0.0, 0.24, 0.0, 0.0, 0.33, 0.34, BOX + 0.1, 0.42, BOX_AWAY, BOX, 0.76, BOX_AWAY, BOX, 0.84, 0.36, BOX + 0.06,
    0.94, 0.0, 0.0, 1.0, 0.0, 0.0,
)
private val STEP_HIPS = Track(
    2, 0.0, 0.0, 0.965, 0.18, 0.16, 0.955, 0.24, 0.26, 1.0, 0.38, BOX_AWAY - 0.02, BOX + 0.955, 0.5, BOX_AWAY, BOX + 0.965,
    0.58, BOX_AWAY - 0.06, BOX + 0.93, 0.74, 0.2, 1.0, 0.8, 0.12, 0.965, 0.94, 0.0, 0.965, 1.0, 0.0, 0.965,
)
private val STEP_LEAN = Track(1, 0.0, 2.0, 0.2, 24.0, 0.36, 12.0, 0.48, 2.0, 0.7, 16.0, 0.94, 2.0, 1.0, 2.0)

/** Links hoch, rechts hoch, links runter, rechts runter. */
internal val STEP_UP = Motion { phase ->
    val swing = 16 * sin(2 * PI * phase)
    hips(STEP_HIPS.at(phase, 0), STEP_HIPS.at(phase, 1))
    lean = STEP_LEAN.at(phase)
    head = lean * 0.4
    onLeft {
        foot(STEP_LEFT_FOOT.at(phase, 0), 0.12, STEP_LEFT_FOOT.at(phase, 1))
        arm(-swing, 9.0, 30.0)
    }
    onRight {
        foot(STEP_RIGHT_FOOT.at(phase, 0), 0.12, STEP_RIGHT_FOOT.at(phase, 1))
        arm(swing, 9.0, 30.0)
    }
}

/** Steigt von [a] nach [b] auf 1, bleibt bis [c] und fällt bis [d] zurück. */
private fun pulse(t: Double, a: Double, b: Double, c: Double, d: Double): Double = when {
    t < a || t > d -> 0.0
    t < b -> smooth((t - a) / (b - a))
    t < c -> 1.0
    else -> 1 - smooth((t - c) / (d - c))
}

/** Aus der Deckung: Jab, Cross, Jab und Cross, Haken. Die Füße federn mit. */
internal val STRAIGHTS = Motion { phase ->
    val jab = max(pulse(phase, 0.04, 0.1, 0.12, 0.2), pulse(phase, 0.42, 0.47, 0.49, 0.55))
    val cross = max(pulse(phase, 0.18, 0.25, 0.28, 0.38), pulse(phase, 0.52, 0.59, 0.62, 0.72))
    val hook = pulse(phase, 0.72, 0.8, 0.83, 0.95)
    val bounce = abs(sin(2 * PI * phase * 2))
    hips(0.02 * jab + 0.05 * cross, 0.905 + 0.022 * bounce)
    lean = 9 + 5 * cross
    head = 3.0
    twist = -26 - 12 * jab + 58 * cross - 24 * hook
    onLeft {
        foot(0.24, 0.13, 0.012 * bounce)
        pitch = 6 * bounce
        toes = 12.0
        hand(mix(mix(0.3, 0.86, jab), 0.46, hook), mix(mix(0.17, 0.02, jab), -0.1, hook), 1.66)
        if (hook > 0.3) elbow(-0.2, 1.0, 0.1) else elbow(-0.2, 0.5, -1.0)
    }
    onRight {
        foot(-0.22, 0.16, 0.012 * bounce)
        pitch = 22 + 16 * cross
        toes = 34 - 30 * cross
        hand(mix(0.22, 0.92, cross), mix(0.2, -0.04, cross), mix(1.6, 1.66, cross))
        elbow(-0.2, 0.5, -1.0)
    }
}

private val HOOKS_LEFT_HAND = Track(
    3, 0.0, 0.3, 0.17, 1.66, 0.06, 0.2, 0.24, 1.26, 0.12, 0.52, 0.04, 1.72, 0.15, 0.52, 0.04, 1.72, 0.25, 0.3, 0.17, 1.66,
    0.5, 0.3, 0.17, 1.66, 0.57, 0.38, 0.42, 1.58, 0.63, 0.54, -0.06, 1.66, 0.66, 0.54, -0.06, 1.66, 0.76, 0.3, 0.17, 1.66, 1.0, 0.3, 0.17, 1.66,
)
private val HOOKS_RIGHT_HAND = Track(
    3, 0.0, 0.22, 0.2, 1.6, 0.22, 0.22, 0.2, 1.6, 0.3, 0.14, 0.24, 1.22, 0.37, 0.56, 0.02, 1.74, 0.4, 0.56, 0.02, 1.74, 0.5, 0.22, 0.2, 1.6,
    0.72, 0.22, 0.2, 1.6, 0.8, 0.26, 0.46, 1.56, 0.87, 0.56, -0.06, 1.66, 0.9, 0.56, -0.06, 1.66, 1.0, 0.22, 0.2, 1.6,
)
private val HOOKS_TWIST = Track(
    1, 0.0, -26.0, 0.06, -8.0, 0.12, -46.0, 0.16, -46.0, 0.25, -26.0, 0.3, -34.0, 0.37, 34.0, 0.41, 34.0, 0.5, -26.0, 0.57, -6.0, 0.63, -50.0,
    0.67, -50.0, 0.76, -26.0, 0.8, -34.0, 0.87, 36.0, 0.91, 36.0, 1.0, -26.0,
)
private val HOOKS_DIP = Track(1, 0.0, 0.0, 0.06, 1.0, 0.13, 0.0, 0.24, 0.0, 0.3, 1.0, 0.38, 0.0, 1.0, 0.0)
private val HOOKS_PUSH = Track(1, 0.0, 0.0, 0.3, 0.0, 0.37, 1.0, 0.5, 0.0, 0.8, 0.0, 0.87, 1.0, 1.0, 0.0)

/** Aufwärtshaken links und rechts, dann Haken links und rechts. */
internal val HOOKS = Motion { phase ->
    val dip = HOOKS_DIP.at(phase)
    val push = HOOKS_PUSH.at(phase)
    hips(0.03 * push, 0.905 - 0.09 * dip)
    lean = 10 + 4 * dip
    head = 3.0
    twist = HOOKS_TWIST.at(phase)
    onLeft {
        foot(0.24, 0.13, 0.0)
        toes = 12.0
        hand(HOOKS_LEFT_HAND.at(phase, 0), HOOKS_LEFT_HAND.at(phase, 1), HOOKS_LEFT_HAND.at(phase, 2))
        if (phase > 0.52 && phase < 0.74) elbow(-0.2, 1.0, 0.1) else elbow(-0.2, 0.4, -1.0)
    }
    onRight {
        foot(-0.22, 0.16, 0.0)
        pitch = 20 + 18 * push
        toes = 34 - 28 * push
        hand(HOOKS_RIGHT_HAND.at(phase, 0), HOOKS_RIGHT_HAND.at(phase, 1), HOOKS_RIGHT_HAND.at(phase, 2))
        if (phase > 0.75 && phase < 0.97) elbow(-0.2, 1.0, 0.1) else elbow(-0.2, 0.4, -1.0)
    }
}

/** Hier steht die Mitte des Körpers nach jedem Seitschritt. */
private val FOOTWORK_PLACES = doubleArrayOf(0.0, 0.24, 0.48, 0.24, 0.0, -0.24, -0.48, -0.24)

/** Seitschritte in der Deckung. Der Fuß auf der Seite, zu der es geht, setzt zuerst um. */
internal val FOOTWORK = Motion { phase ->
    val n = FOOTWORK_PLACES.size
    val step = phase * n
    val i = step.toInt()
    val t = step - i
    val from = FOOTWORK_PLACES[i]
    val to = FOOTWORK_PLACES[(i + 1) % n]
    val first = smooth(t / 0.48)
    val second = smooth((t - 0.44) / 0.48)
    val leftWay = if (to > from) first else second
    val rightWay = if (to > from) second else first
    val middle = mix(from, to, smooth((t - 0.1) / 0.8))
    hips(0.0, 0.895 + 0.02 * sin(PI * t))
    hipsSide = middle
    lean = 9.0
    head = 3.0
    twist = -26.0
    elbow(-0.2, 0.5, -1.0)
    onLeft {
        foot(0.22, 0.14 + mix(from, to, leftWay), 0.05 * sin(PI * leftWay))
        toes = 12.0
        pitch = 5.0
        hand(0.3, 0.17 + middle, 1.65)
    }
    onRight {
        foot(-0.22, 0.16 - mix(from, to, rightWay), 0.05 * sin(PI * rightWay))
        toes = 32.0
        pitch = 20.0
        hand(0.22, 0.2 - middle, 1.59)
    }
}

private val DRINK_HAND = Track(
    3, 0.0, 0.12, 0.22, 0.86, 0.1, 0.44, 0.1, 0.8, 0.36, 0.44, 0.1, 0.8, 0.48, 0.24, 0.1, 1.5, 0.56, 0.215, 0.05, 1.66, 0.8, 0.215, 0.05, 1.68,
    0.92, 0.2, 0.22, 1.1, 1.0, 0.12, 0.22, 0.86,
)
private val DRINK_TILT = Track(1, 0.0, 0.0, 0.5, 0.0, 0.6, 62.0, 0.78, 82.0, 0.86, 0.0, 1.0, 0.0)
private val DRINK_LEAN = Track(1, 0.0, 2.0, 0.12, 22.0, 0.34, 22.0, 0.48, 0.0, 0.6, -6.0, 0.8, -9.0, 0.92, 0.0, 1.0, 2.0)
private val DRINK_HEAD = Track(1, 0.0, 0.0, 0.12, 26.0, 0.34, 26.0, 0.5, 0.0, 0.6, -14.0, 0.78, -24.0, 0.88, 0.0, 1.0, 0.0)

/** Becher füllen, trinken, wegstellen. */
internal val DRINKING = Motion { phase ->
    val tilt = radians(DRINK_TILT.at(phase))
    lean = DRINK_LEAN.at(phase)
    head = DRINK_HEAD.at(phase)
    bend = lean * 0.3
    arm(3.0, 9.0, 16.0)
    holdsCup = phase > 0.06 && phase < 0.97
    onLeft {
        hand(DRINK_HAND.at(phase, 0), DRINK_HAND.at(phase, 1), DRINK_HAND.at(phase, 2))
        elbow(-0.4, 0.5, -1.0)
        grip(-sin(tilt), 0.0, cos(tilt))
    }
}
