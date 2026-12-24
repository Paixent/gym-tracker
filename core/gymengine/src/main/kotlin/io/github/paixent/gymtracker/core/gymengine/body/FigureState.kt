package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseValues
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.solid.Tag

/** Was das Männchen in einem Augenblick tut. Wird überschrieben statt neu angelegt. */
internal class FigureState {
    @JvmField val pose = WorldPose()

    /** Steht noch oder schon hinter der Tür. */
    @JvmField var isHidden = false

    @JvmField var passage = Passage.NONE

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
        passage = Passage.NONE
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

internal enum class Passage { NONE, ENTERING, LEAVING }

/** Gewicht aus einem Regal. */
internal class HeldThing(
    @JvmField val source: Machine,
    /** Diese Teile fehlen solange im Regal. */
    @JvmField val tags: List<Tag>,
    @JvmField val radiusRight: Double,
    @JvmField val radiusLeft: Double,
    /** Richtung des Griffs im Regal. */
    @JvmField val axis: Point3,
) {
    /** Bestimmt die Farbe der Kettlebell. */
    val level: Int get() = source.level
}
