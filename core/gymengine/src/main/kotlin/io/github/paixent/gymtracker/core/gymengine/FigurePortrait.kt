package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.body.FigureRig
import io.github.paixent.gymtracker.core.gymengine.body.FigureState
import io.github.paixent.gymtracker.core.gymengine.body.Posing
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercises
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseFrame
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.PURE_BLACK
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.render.materialsOf
import io.github.paixent.gymtracker.core.gymengine.render.outfitMaterials
import io.github.paixent.gymtracker.core.gymengine.scene.figureRig
import kotlin.math.min

/** Das Männchen allein und groß, langsam bei Bizepscurls. */
class FigurePortrait(look: Look) {
    private val rig: FigureRig = figureRig(RoomStyle.KELLER, look)
    private val renderer = PartRenderer(Palette(materialsOf(RoomStyle.KELLER, DEFAULT_ACCENT) + outfitMaterials(look)))
    private val posing = Posing(rig.shape)
    private val exercise = Exercises.byId("bizepscurl")
    private val state = FigureState()
    private val path = Contours()
    private var last = -1.0
    private var way = 0.0

    /** Malt das Bild zum Zeitpunkt [time] in Sekunden auf eine Fläche von [width] mal [height] Bildpunkten. */
    fun paint(pen: Pen, width: Int, height: Int, density: Double, time: Double) {
        val seconds = if (last < 0) 0.0 else (time - last).coerceIn(0.0, 0.1)
        last = time
        way += seconds * 0.8
        val phase = way / exercise.seconds
        val scale = min(height / 2.95, width / 2.35)
        val floor = height / 2.0 + 1.08 * scale
        state.reset()
        posing.pose(exercise, phase, FRAME, null, state.pose)
        state.setValues(posing.values)
        state.exercise = exercise
        state.hold = exercise.hold
        rig.pose(state, seconds, 1.0)
        renderer.prepare(scale, width / 2.0, floor, density)
        rig.parts.forEach(renderer::update)
        path.clear()
        path.ellipse(width / 2f, floor.toFloat(), (0.62 * scale).toFloat(), (0.34 * scale).toFloat())
        pen.fill(path, PURE_BLACK, 0.28f)
        renderer.draw(pen, rig.parts)
    }

    private companion object {
        val FRAME = PoseFrame(0.0, 0.0, 45.0)
    }
}
