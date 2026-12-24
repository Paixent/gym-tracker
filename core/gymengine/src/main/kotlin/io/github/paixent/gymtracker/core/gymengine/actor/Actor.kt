package io.github.paixent.gymtracker.core.gymengine.actor

import io.github.paixent.gymtracker.core.gymengine.SceneEvent
import io.github.paixent.gymtracker.core.gymengine.Training
import io.github.paixent.gymtracker.core.gymengine.body.BodyShape
import io.github.paixent.gymtracker.core.gymengine.body.FigureState
import io.github.paixent.gymtracker.core.gymengine.body.Posing
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.floorplan.FloorPoint
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import kotlin.math.ceil
import kotlin.math.min

/**
 * Das Männchen: kommt herein, geht zu einer Station, trainiert, räumt auf, macht weiter oder geht nach Hause.
 * Alles ist eine Kette von Stücken. Ist sie leer, wird das Nächste geplant.
 */
internal class Actor(
    private var shape: BodyShape, private val onEvent: (SceneEvent) -> Unit,
    private val random: SeededRandom = SeededRandom(7),
    private val choose: (Stage, Training, Exercise?, Int) -> List<Exercise> = ExerciseChooser(random).let { c ->
        { stage, training, last, done -> c.choose(stage.plan, training, last, done) }
    },
) {
    /** Was gerade zu sehen ist. Gilt nur, solange [isPresent]. */
    val state = FigureState()
    val bounce = Bounce()

    private var posing = Posing(shape)
    private var stage: Stage? = null
    private val queue = ArrayDeque<Segment>()

    /** Zeit im vordersten Stück der Kette. */
    private var time = 0.0

    /** Wo das Männchen nach dem letzten Stück steht, null wenn niemand da ist. */
    private var stance: Stance? = null
    private var load: Load? = null
    private var training: Training? = null
    private var isCutShort = false
    private var isLeaving = false
    private var last: Exercise? = null
    private var done = 0

    val isPresent: Boolean get() = stance != null

    /** Ob [advance] etwas zu tun hat. */
    val isActive: Boolean get() = stage != null && (isPresent || training != null)

    fun setBody(shape: BodyShape) {
        if (shape === this.shape) return
        this.shape = shape
        posing = Posing(shape)
        startAgain()
    }

    /** Neue Möbel: Wer da ist, steht danach auf der nächsten freien Stelle und plant neu. */
    fun setStage(stage: Stage) {
        this.stage = stage
        startAgain()
    }

    private fun startAgain() {
        queue.clear()
        load = null
        time = 0.0
        isLeaving = false
        val from = stance ?: return
        val plan = stage!!.plan
        val at = plan.freeSpot(from.at.x, from.at.y, 0.4) ?: FloorPoint(plan.doorX, plan.doorY)
        stance = script(from).standing(at, from.yaw)
    }

    /** Null heißt nach Hause gehen. Was gerade läuft, wird höchstens noch bis zum Ende der Wiederholung gezeigt. */
    fun setTraining(training: Training?) {
        val isSame = training != null && training.exerciseId == this.training?.exerciseId && training.equipment == this.training?.equipment
        this.training = training
        if (!isSame) isCutShort = true
    }

    private fun script(from: Stance) = Script(stage!!, posing, random, bounce, from, load)

    /** Lässt [seconds] vergehen. */
    fun advance(seconds: Double) {
        if (stage == null) return
        if (isCutShort) cutShort()
        time += seconds
        while (true) {
            if (queue.isEmpty()) {
                if (stance == null && training == null) return
                plan()
                time = min(time, 0.02)
                if (queue.isEmpty()) return
            }
            val s = queue.first()
            s.onStart?.invoke()
            s.onStart = null
            if (time < s.seconds) {
                state.reset()
                s.show(time, state)
                state.passage = s.passage
                return
            }
            time -= s.seconds
            queue.removeFirst()
            if (queue.isEmpty() && isLeaving) {
                isLeaving = false
                stance = null
            }
        }
    }

    private fun plan() {
        val from = stance
        val next = training
        val script = script(from ?: Stance(FloorPoint(0.0, 0.0), 0.0, state.pose))
        if (from == null) {
            script.enter()
        } else if (next == null) {
            script.putBack()
            isLeaving = script.leave()
            if (!isLeaving) {
                // eingesperrt: Dann ist er eben weg
                stance = null
                load = null
                return
            }
        } else {
            isCutShort = false
            perform(from, next)
            return
        }
        follow(script)
    }

    private fun perform(from: Stance, training: Training) {
        for (e in choose(stage!!, training, last, done)) {
            val script = script(from)
            if (!Performance(script, e, if (e.isWarmUp) 1 else 2).write()) continue
            if (e !== last || !e.isWarmUp) announce(e, script)
            last = e
            done++
            follow(script)
            return
        }
        follow(script(from).apply { idle(2.0) })
    }

    private fun announce(e: Exercise, script: Script) {
        val source = script.load?.thing?.source
        val item = e.item ?: source?.item
        val id = if (e.item != null) stage!!.plan.items.first { it.item == e.item }.id else source?.id
        script.segments.first().onStart = { onEvent(SceneEvent.StationChanged(id, item?.nameDe ?: "Aufwärmen", e.id, e.nameDe)) }
    }

    private fun follow(script: Script) {
        queue.addAll(script.segments)
        stance = script.stance
        load = script.load
    }

    private fun cutShort() {
        val s = queue.firstOrNull() ?: return
        if (s.repetitionSeconds > 0) s.seconds = min(s.seconds, ceil((time + 0.01) / s.repetitionSeconds) * s.repetitionSeconds + s.rampSeconds)
        queue.removeAll { it !== s && (it.repetitionSeconds > 0 || it.isRest) }
        isCutShort = false
    }
}
