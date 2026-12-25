package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.body.Joints
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import kotlin.math.max
import kotlin.math.min

/** Wo ein Gerät im Bild hingehört, solange das Männchen da ist. */
internal enum class Layer {
    /** Nirgends in seiner Nähe. */
    FREE,
    BEHIND,

    /** Berührt es, die Teile werden zusammen mit dem Körper sortiert. */
    MIXED,
    IN_FRONT,
}

/** Verteilt die Geräte auf die Schichten vor und hinter dem Männchen. Die Geräte behalten untereinander ihre Reihenfolge. */
internal class FigureLayers {
    private var layers = arrayOfNulls<Layer>(32)
    private val figure = ScreenArea()
    private val ground = Footprint()
    private val core = Footprint()

    operator fun get(i: Int): Layer = layers[i]!!

    /** [used] ist das Gerät, an dem trainiert wird, [hips] die Hüfte und [parts] alles Bewegliche am Männchen. */
    fun sort(exhibits: List<Exhibit>, used: Exhibit?, joints: Joints, hips: Point3, parts: List<Part>, view: Projection) {
        if (layers.size < exhibits.size) layers = arrayOfNulls(exhibits.size * 2)
        measure(joints, hips, parts, view)
        for (i in exhibits.indices) {
            val e = exhibits[i]
            layers[i] = when {
                e === used || ground.touches(e.footprint) -> Layer.MIXED
                !e.area.touches(figure) -> Layer.FREE
                isInFront(e.footprint) -> Layer.IN_FRONT
                else -> Layer.BEHIND
            }
            if (layers[i] == Layer.FREE) {
                if (coversFront(exhibits, i)) layers[i] = Layer.IN_FRONT
            } else if (layers[i] != Layer.IN_FRONT) {
                mixCovered(exhibits, i)
            }
        }
    }

    private fun measure(joints: Joints, hips: Point3, parts: List<Part>, view: Projection) {
        var x0 = min(joints.torso.hips.x, joints.head.x)
        var y0 = min(joints.torso.hips.y, joints.head.y)
        var x1 = max(joints.torso.hips.x, joints.head.x)
        var y1 = max(joints.torso.hips.y, joints.head.y)
        for (g in -1..1 step 2) {
            val s = joints.side(g)
            x0 = min(x0, min(s.wrist.x, min(s.ankle.x, s.knee.x)))
            y0 = min(y0, min(s.wrist.y, min(s.ankle.y, s.knee.y)))
            x1 = max(x1, max(s.wrist.x, max(s.ankle.x, s.knee.x)))
            y1 = max(y1, max(s.wrist.y, max(s.ankle.y, s.knee.y)))
        }
        ground.set(x0 - 0.07, y0 - 0.07, x1 - x0 + 0.14, y1 - y0 + 0.14)
        core.set(hips.x - 0.16, hips.y - 0.16, 0.32, 0.32)
        figure.clear()
        for (i in parts.indices) {
            val p = parts[i]
            figure.include(
                (p.left - view.originX) / view.scale, (p.top - view.originY) / view.scale,
                (p.right - view.originX) / view.scale, (p.bottom - view.originY) / view.scale,
            )
        }
    }

    private fun isInFront(f: Footprint): Boolean {
        val byCore = f.comparedTo(core)
        if (byCore != 0) return byCore > 0
        val byGround = f.comparedTo(ground)
        if (byGround != 0) return byGround > 0
        return f.x + f.width / 2 + f.y + f.depth / 2 > core.x + core.y + 0.32
    }

    private fun coversFront(exhibits: List<Exhibit>, i: Int): Boolean {
        for (j in 0 until i) if (layers[j] == Layer.IN_FRONT && exhibits[j].area.touches(exhibits[i].area)) return true
        return false
    }

    /** Was unter Gerät [i] liegen muss, darf nicht erst nach dem Männchen kommen. */
    private fun mixCovered(exhibits: List<Exhibit>, i: Int) {
        for (j in 0 until i) {
            if (layers[j] != Layer.IN_FRONT || !exhibits[j].area.touches(exhibits[i].area)) continue
            layers[j] = Layer.MIXED
            mixCovered(exhibits, j)
        }
    }
}
