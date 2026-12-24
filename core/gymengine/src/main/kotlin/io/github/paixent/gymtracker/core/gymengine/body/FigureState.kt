package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseValues
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3

/** Was das Männchen in einem Augenblick tut. Wird überschrieben statt neu angelegt. */
internal class FigureState {
    @JvmField val pose = WorldPose()

    /** Steht noch oder schon hinter der Tür. */
    @JvmField var isHidden = false

    /** Geht gerade durch die Tür. */
    @JvmField var opensDoor = false

    @JvmField var hold: Hold? = null
    @JvmField var held: HeldThing? = null

    /** Beim Greifen und Ablegen 0 bis 1: so weit ist die Hantel aus der Lage im Regal gedreht. Sonst [NOT_TURNING]. */
    @JvmField var turnFromShelf = NOT_TURNING

    @JvmField var exercise: Exercise? = null
    @JvmField var machine: Machine? = null

    /** Zeit in der Übung, gezählt in Wiederholungen. */
    @JvmField var phase = 0.0

    /** So fest halten die Hände die Stange oder den Griff der Maschine, 0 gar nicht. */
    @JvmField var grab = 1.0
    @JvmField var press = 0.0

    /** Umdrehungen der Kurbel. */
    @JvmField var turn = 0.0
    @JvmField var holdsCup = false

    fun reset() {
        isHidden = false
        opensDoor = false
        hold = null
        held = null
        turnFromShelf = NOT_TURNING
        exercise = null
        machine = null
        phase = 0.0
        grab = 1.0
        press = 0.0
        turn = 0.0
        holdsCup = false
    }

    fun setValues(values: PoseValues) {
        press = values.press
        turn = values.turn
        holdsCup = values.holdsCup
    }

    companion object {
        const val NOT_TURNING = -1.0
    }
}

/** Gewicht aus einem Regal. */
internal class HeldThing(
    /** Stufe des Regals, sie bestimmt die Farbe der Kettlebell. */
    @JvmField val level: Int,
    @JvmField val radiusRight: Double,
    @JvmField val radiusLeft: Double,
    /** Richtung des Griffs im Regal. */
    @JvmField val axis: Point3,
)
