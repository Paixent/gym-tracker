package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.equipment.Rack

// Übungen im Power Rack.

private val KNIEBEUGE = Exercise("kniebeuge", "Kniebeuge mit Langhantel") {
    station(Equipment.POWER_RACK, x = 1.2, y = 1.5)
    entry = Stand(1.56, 1.5, 0.0)
    seconds = 3.0
    hold = Hold.BAR_ON_BACK
    handsOnChest()
    unrackAt = frame.movedTo(1.435, 1.5)
    base(STANDING) {
        foot(0.0, 0.24, 0.0); toes = 22.0; knee(1.0, 0.45, 0.0); hand(-0.15, 0.47, 0.035); elbow(-0.5, 0.1, -1.0); grip(0.0, 1.0, 0.0)
    }
    key(0.0) { hips(0.0, 0.955); lean = 5.0; head = 0.0; bend = 0.0 }
    key(0.42, until = 0.5) { hips(-0.26, 0.47); lean = 35.0; head = 12.0; bend = -7.0 }
    backToStart(0.86)
}

private val KLIMMZUG = Exercise("klimmzug", "Klimmzug") {
    station(Equipment.POWER_RACK, x = 1.5, y = 1.5, yaw = 180.0, support = 2.55)
    entry = Stand(1.62, 1.5, 180.0)
    seconds = 2.8
    hanging()
    handRail = HandRail { _, side, out -> out.set(Rack.FRONT_X, 1.5 - 0.46 * side, 2.55) }
    base { inTheAir(); elbow(0.15, 1.0, -0.8); grip(0.0, 1.0, 0.0); knee(1.0, 0.1, 0.1); pitch = 30.0; toes = 4.0 }
    key(0.0) { hips(-0.03, 1.3); lean = 2.0; head = -6.0; bend = 0.0; foot(-0.16, 0.1, 0.45) }
    key(0.38, until = 0.46) { hips(-0.12, 1.83); lean = -8.0; head = -14.0; bend = -8.0; foot(-0.26, 0.09, 1.02) }
    backToStart(0.94)
}

private val FRONT_RACK = Exercise("front_rack", "Frontkniebeuge im Rack") {
    station(Equipment.POWER_RACK, x = 1.07, y = 1.5)
    entry = Stand(1.6, 1.5, 0.0)
    seconds = 3.0
    hold = Hold.BAR
    handsOnChest()
    unrackAt = frame
    base(FRONT_RACKED)
    mount(DUCKING_UNDER)
    key(0.0) { hips(0.0, 0.955); lean = 1.0; head = 0.0; bend = 0.0 }
    key(0.42, until = 0.5) { hips(-0.2, 0.47); lean = 20.0; head = 0.0; bend = -6.0 }
    backToStart(0.86)
}

private val SCHULTER_RACK = Exercise("schulter_rack", "Schulterdrücken im Rack") {
    station(Equipment.POWER_RACK, x = 1.07, y = 1.5)
    entry = Stand(1.6, 1.5, 0.0)
    seconds = 2.5
    hold = Hold.BAR
    unrackAt = frame
    base(STANDING) { foot(0.0, 0.19, 0.0); elbow(0.35, 0.55, -1.0); grip(0.0, 1.0, 0.0) }
    mount(DUCKING_UNDER)
    key(0.0) { hand(0.2, 0.42, 1.62); lean = -5.0; head = -6.0 }
    key(0.36, until = 0.46) { hand(0.02, 0.42, 2.24); lean = 1.0; head = 2.0 }
    backToStart(0.92)
}

private val GOOD_MORNING = Exercise("good_morning", "Good Morning") {
    station(Equipment.POWER_RACK, x = 0.98, y = 1.5)
    entry = Stand(1.56, 1.5, 0.0)
    seconds = 3.0
    hold = Hold.BAR_ON_BACK
    handsOnChest()
    unrackAt = frame.movedTo(1.435, 1.5)
    base(STANDING) {
        foot(0.0, 0.19, 0.0); toes = 10.0; knee(1.0, 0.15, 0.0); hand(-0.15, 0.47, 0.035); elbow(-0.5, 0.1, -1.0); grip(0.0, 1.0, 0.0)
    }
    key(0.0) { hips(0.0, 0.96); lean = 3.0 }
    key(0.42, until = 0.48) { hips(-0.27, 0.915); lean = 70.0; head = 44.0; bend = -5.0 }
    backToStart(0.9)
}

private val WADEN_RACK = Exercise("waden_rack", "Wadenheben mit Langhantel") {
    station(Equipment.POWER_RACK, x = 1.2, y = 1.5)
    entry = Stand(1.56, 1.5, 0.0)
    seconds = 1.9
    hold = Hold.BAR_ON_BACK
    handsOnChest()
    unrackAt = frame.movedTo(1.435, 1.5)
    base(STANDING) { foot(0.0, 0.15, 0.0); toes = 6.0; hand(-0.15, 0.47, 0.035); elbow(-0.5, 0.1, -1.0); grip(0.0, 1.0, 0.0) }
    key(0.0) { hips(0.0, 0.96); lean = 3.0 }
    key(0.36, until = 0.52) { hips(0.04, 1.05); lean = 2.0; foot(0.035, 0.15, 0.095); pitch = 36.0 }
    backToStart(0.94)
}

internal val RACK_EXERCISES: List<Exercise> = listOf(
    KNIEBEUGE, KLIMMZUG, FRONT_RACK, SCHULTER_RACK, GOOD_MORNING, WADEN_RACK,
)
