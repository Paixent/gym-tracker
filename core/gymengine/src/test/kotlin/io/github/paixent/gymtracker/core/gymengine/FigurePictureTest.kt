package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.body.FigureRig
import io.github.paixent.gymtracker.core.gymengine.body.FigureState
import io.github.paixent.gymtracker.core.gymengine.body.PoseBlend
import io.github.paixent.gymtracker.core.gymengine.body.Posing
import io.github.paixent.gymtracker.core.gymengine.body.WorldPose
import io.github.paixent.gymtracker.core.gymengine.compare.Recorder
import io.github.paixent.gymtracker.core.gymengine.compare.Reference
import io.github.paixent.gymtracker.core.gymengine.equipment.ItemModel
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.equipment.solidsOf
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercises
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseFrame
import io.github.paixent.gymtracker.core.gymengine.exercise.STANDING
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.render.materialsOf
import io.github.paixent.gymtracker.core.gymengine.render.outfitMaterials
import org.junit.Test

/** Jede Übung sieht aus wie in der Simulation: Haltung, Dinge in der Hand, bewegtes Gerät, beide Körper, beide Hosen. */
class FigurePictureTest {
    private val reference = Reference.load("poses")
    private val renderer = PartRenderer(Palette(materialsOf(RoomStyle.KELLER, DEFAULT_ACCENT) + outfitMaterials(Look())))
    private val state = FigureState()

    @Test
    fun allExercisesMatchTheSimulation() {
        renderer.prepare(80.0, 400.0, 300.0, 2.0)
        var n = 0
        for (e in Exercises.all) {
            for (body in Body.entries) {
                for (isLong in listOf(true, false)) compare(e, body, isLong, n++)
            }
        }
        // Beide Arme liegen bei spiegelgleichen Haltungen gleich weit vorne. Rauschen in der 13. Stelle entscheidet dann, wer zuerst kommt.
        reference.finish("Männchen", ties = 30)
    }

    private fun compare(e: Exercise, body: Body, isLong: Boolean, n: Int) {
        val rig = FigureRig(RoomStyle.KELLER, body, isLong)
        val posing = Posing(rig.shape)
        val item = e.item
        val machine = item?.let {
            val level = 1 + (n + 1) % 3
            Machine(1, ItemModel(it, level, solidsOf(it, RoomStyle.KELLER, level, withBar = true)), Cell(2, 2), n % 4, 0.9)
        }
        val place = machine?.placement
        val frame = if (machine == null) e.frame.movedTo(3.0, 3.0) else e.frame
        fun paint(title: String, seconds: Double) {
            rig.pose(state, seconds, 0.95)
            rig.parts.forEach(renderer::update)
            val recorder = Recorder()
            renderer.draw(recorder, rig.parts)
            reference.check("${e.id} ${body.name.lowercase()} ${if (isLong) "lang" else "kurz"} $title", recorder)
        }
        state.reset()
        state.exercise = e
        state.machine = machine
        state.hold = e.hold
        for (i in 0 until 7) {
            val phase = i * 0.143 + if (i > 3) 1 else 0
            posing.pose(e, phase, frame, place, state.pose)
            state.setValues(posing.values)
            state.phase = phase
            state.turn = phase
            paint("$i", if (i > 0) 0.03 else 0.0)
        }
        val standing = Exercise.poseOf(STANDING) {
            foot(0.0, 0.142, 0.0)
            arm(3.0, 9.0, 14.0)
        }
        val at = place?.point(e.entry.x, e.entry.y, 0.0, Point3()) ?: Point3(3.0, 3.0, 0.0)
        val yaw = if (place != null) e.entry.yaw + place.yaw else e.frame.yaw
        val start = posing.pose(standing, PoseFrame(at.x, at.y, yaw), null, WorldPose())
        val first = posing.pose(e, 0.0, frame, place, WorldPose())
        state.setValues(posing.values)
        val mounts = e.mounts.map { posing.pose(it, frame, place, WorldPose()) }
        val blend = PoseBlend(start, *mounts.toTypedArray(), first)
        state.phase = 0.0
        state.hold = null
        state.turn = 0.0
        for (t in listOf(0.25, 0.7)) {
            blend.stepping(t, rig.shape.size, state.pose)
            state.grab = t
            paint("hin$t", 0.05)
        }
        state.grab = 1.0
    }
}
