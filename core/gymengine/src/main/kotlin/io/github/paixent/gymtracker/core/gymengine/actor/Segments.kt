package io.github.paixent.gymtracker.core.gymengine.actor

import io.github.paixent.gymtracker.core.gymengine.body.FigureState
import io.github.paixent.gymtracker.core.gymengine.body.Passage
import io.github.paixent.gymtracker.core.gymengine.body.PoseBlend
import io.github.paixent.gymtracker.core.gymengine.body.Posing
import io.github.paixent.gymtracker.core.gymengine.body.WorldPose
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseFrame
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseValues
import io.github.paixent.gymtracker.core.gymengine.geometry.Placement
import io.github.paixent.gymtracker.core.gymengine.geometry.smooth
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Ein Stück Handlung. Die Kette solcher Stücke ist alles, was das Männchen als Nächstes tut. */
internal abstract class Segment(seconds: Double) {
    /** Darf kürzer werden, wenn sich das Training ändert. */
    var seconds = max(0.01, seconds)

    /** Dauer einer Wiederholung, 0 wenn dieses Stück keine Übung ist. */
    open val repetitionSeconds: Double get() = 0.0

    /** Verlängerung durch An- und Auslaufen. */
    open val rampSeconds: Double get() = 0.0

    /** Pause zwischen zwei Sätzen. */
    open val isRest: Boolean get() = false
    var passage = Passage.NONE

    /** Läuft einmal, sobald dieses Stück beginnt. */
    var onStart: (() -> Unit)? = null

    /** Schreibt den Zustand [t] Sekunden nach Beginn in das geleerte [out]. */
    abstract fun show(t: Double, out: FigureState)
}

/** Wippen im Takt der Musik, 0 bis 1. */
internal class Bounce {
    @JvmField var amount = 0.0
}

internal class HiddenSegment(private val pose: WorldPose, seconds: Double) : Segment(seconds) {
    override fun show(t: Double, out: FigureState) {
        out.pose.set(pose)
        out.isHidden = true
    }
}

/** Ein paar kleine Schritte durch die Haltungen von [blend]. */
internal class StepSegment(
    private val blend: PoseBlend, private val size: Double, seconds: Double, private val load: Load? = null, private val machine: Machine? = null,
) : Segment(seconds) {
    override fun show(t: Double, out: FigureState) {
        blend.stepping(t / seconds, size, out.pose)
        out.carry(load)
        out.machine = machine
    }
}

internal class WalkSegment(
    private val plan: WalkPlan, private val from: WorldPose, private val to: WorldPose, private val load: Load?, private val posing: Posing,
) : Segment(plan.steps * WalkPlan.STEP_SECONDS) {
    override fun show(t: Double, out: FigureState) {
        val pose = out.pose
        plan.pose(t / WalkPlan.STEP_SECONDS, load?.hold == Hold.DUMBBELLS, posing, pose)
        if (load != null && load.hold != Hold.DUMBBELLS) posing.holdInFront(pose, load.hold == Hold.KETTLEBELL)
        if (t < SOFT) pose.mix(from, pose, smooth(t / SOFT))
        if (t > seconds - SOFT) pose.mix(pose, to, smooth((t - seconds + SOFT) / SOFT))
        out.carry(load)
    }

    private companion object {
        /** Solange gehen die Arme von der Haltung davor in das Schwingen über und am Ende zurück. */
        const val SOFT = 0.3
    }
}

/** Steht und atmet. */
internal class IdleSegment(private val pose: WorldPose, seconds: Double, private val load: Load?, private val bounce: Bounce) : Segment(seconds) {
    override fun show(t: Double, out: FigureState) {
        val s = sin(t * 2.4)
        out.pose.set(pose)
        out.pose.lean += 0.7 * s
        out.pose.hips.z -= 0.004 * (1 + s) + 0.016 * bounce.amount
        out.carry(load)
    }
}

/** Nimmt ein Gewicht aus dem Regal. */
internal class TakeSegment(private val load: Load) : Segment(1.2) {
    private val path = PoseBlend(load.pickup.reaching, load.pickup.lifting, load.pickup.carrying)

    override fun show(t: Double, out: FigureState) {
        val u = t / seconds
        if (u < 0.45) {
            out.pose.mix(load.pickup.standing, load.pickup.reaching, smooth(u / 0.45))
            return
        }
        val k = smooth((u - 0.5) / 0.5)
        path.at(k, out.pose)
        out.carry(load)
        out.turnFromShelf = k
    }
}

/** Legt es zurück. */
internal class PutBackSegment(private val load: Load) : Segment(1.05) {
    private val path = PoseBlend(load.pickup.carrying, load.pickup.lifting, load.pickup.reaching)

    override fun show(t: Double, out: FigureState) {
        val u = t / seconds
        if (u > 0.56) {
            out.pose.mix(load.pickup.reaching, load.pickup.standing, smooth((u - 0.56) / 0.44))
            return
        }
        val k = smooth(u / 0.5)
        path.at(k, out.pose)
        out.carry(load)
        out.turnFromShelf = 1 - k
    }
}

/** Was alle Stücke einer Übung gemeinsam haben. */
internal class Station(
    val exercise: Exercise, val machine: Machine?, val frame: PoseFrame, val place: Placement?, val load: Load?, val posing: Posing,
) {
    /** Haltung am Anfang einer Wiederholung. */
    val first = WorldPose()
    private val firstValues = PoseValues()

    init {
        pose(0.0, first)
        firstValues.set(posing.values)
    }

    fun pose(phase: Double, out: WorldPose) = posing.pose(exercise, phase, frame, place, out)

    fun showStart(out: FigureState) {
        out.exercise = exercise
        out.machine = machine
        out.setValues(firstValues)
    }

    fun holdAll(out: FigureState) {
        out.hold = exercise.hold
        out.held = load?.thing
    }
}

/**
 * Geht in die erste Haltung oder mit [isLeaving] wieder heraus. [grabsAtOnce] heißt, die Hände greifen beim Ankommen nach dem Griff,
 * sonst kommt dafür ein eigenes Stück.
 */
internal class MountSegment(
    private val station: Station, private val path: PoseBlend, seconds: Double, private val isLeaving: Boolean, private val grabsAtOnce: Boolean,
) : Segment(seconds) {
    override fun show(t: Double, out: FigureState) {
        path.stepping(t / seconds, station.posing.shape.size, out.pose)
        station.showStart(out)
        out.turn = 0.0
        val u = if (isLeaving) 1 - t / seconds else t / seconds
        out.grab = if (grabsAtOnce) smooth((u - 0.7) / 0.3) else 0.0
        val hold = station.exercise.hold
        if (station.load != null) {
            station.holdAll(out)
        } else if ((hold == Hold.GLOVES || hold == Hold.JUMP_ROPE) && u > 0.5) {
            out.hold = hold
        }
    }
}

/** Hebt die Stange aus der Halterung oder vom Boden. Mit [isReturning] legt es sie zurück. */
internal class BarSegment(private val station: Station, private val path: PoseBlend, seconds: Double, private val isReturning: Boolean) : Segment(seconds) {
    override fun show(t: Double, out: FigureState) {
        path.stepping(t / seconds, station.posing.shape.size, out.pose)
        station.showStart(out)
        out.grab = if (isReturning) 1 - smooth((t - seconds + 0.15) / 0.15) else smooth(t / 0.2)
    }
}

/** Ein Satz. [start] ist die Haltung davor, bei Übungen ohne Halt geht es daraus fließend los und wieder dahin zurück. */
internal class TrainSegment(private val station: Station, private val start: WorldPose) :
    Segment(station.exercise.repetitionCount * station.exercise.seconds + rampOf(station.exercise)) {
    override val repetitionSeconds = station.exercise.seconds
    override val rampSeconds = rampOf(station.exercise)

    override fun show(t: Double, out: FigureState) {
        val ramp = rampSeconds
        val left = seconds - t
        val way = when {
            ramp == 0.0 -> t
            t < ramp -> t * t / (2 * ramp)
            left < ramp -> seconds - ramp - left * left / (2 * ramp)
            else -> t - ramp / 2
        }
        val phase = way / repetitionSeconds
        station.pose(phase, out.pose)
        out.setValues(station.posing.values)
        if (station.exercise.isFlowing) out.pose.mix(start, out.pose, min(smooth(t / 0.45), smooth(left / 0.45)))
        station.holdAll(out)
        out.exercise = station.exercise
        out.machine = station.machine
        out.phase = phase
        out.turn = phase
    }

    private companion object {
        fun rampOf(e: Exercise): Double = if (e.isFlowing || e.stretchSeconds > 0) 0.55 else 0.0
    }
}

/** Schnauft zwischen zwei Sätzen durch. */
internal class RestSegment(private val station: Station, seconds: Double, private val bounce: Bounce) : Segment(seconds) {
    override val isRest get() = true

    override fun show(t: Double, out: FigureState) {
        val k = sin(PI * min(1.0, t / seconds))
        out.pose.set(station.first)
        out.pose.lean += 1.3 * sin(t * 4.2) * k
        out.pose.hips.z -= 0.01 * k * (1 + sin(t * 4.2)) + 0.016 * k * bounce.amount
        station.showStart(out)
        station.holdAll(out)
    }
}

private fun FigureState.carry(load: Load?) {
    hold = load?.hold
    held = load?.thing
}
