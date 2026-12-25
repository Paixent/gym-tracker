package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.PlaceCheck
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.SceneMode
import io.github.paixent.gymtracker.core.gymengine.body.FigureState
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.FloorArea
import io.github.paixent.gymtracker.core.gymengine.render.FloorShadow
import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.room.WALL_HEIGHT
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.Role
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Eine Arbeit ist gerade fertig geworden: Das alte Bild verblasst, Staub steigt auf. */
internal class Renovation(val before: Scenery, val closeUp: FloorPicture?, done: Set<Job>, now: Scenery, isCalm: Boolean) {
    val isNewLight = Job.LICHT in done
    val dust = Dust(if (isCalm) emptyList() else done.toList(), now.room.size, now.room.door, now.room.lamp, before.furnishing.clutter)

    /** 0 bis 1. */
    @JvmField var progress = 0.0

    companion object {
        const val SECONDS = 0.62
    }
}

/** Alles, was sich zwischen zwei Bildern ändert, außer dem Ausschnitt und dem Männchen selbst. */
internal class Moment {
    @JvmField var mode = SceneMode.VIEW

    /** Schläge seit dem Anfang der Musik, [Speaker.STILL] für ein ruhiges Bild. */
    @JvmField var beat = 0.0
    @JvmField var beatSeconds = 0.0
    @JvmField var hasMusic = false

    /** [Drip.STILL] für ein ruhiges Bild. */
    @JvmField var dripTime = 0.0

    /** Helligkeit der alten Glühbirne. */
    @JvmField var bulb = 1.0

    /** Wie weit die Tür offen steht, 0 bis 1. */
    @JvmField var doorway = 0.0

    /** Seit dem letzten Bild vergangen. */
    @JvmField var seconds = 0.0
    @JvmField var figure: FigureState? = null
    @JvmField var drag: Drag? = null
    @JvmField var selected: Long? = null
    @JvmField var isRefused = false
    @JvmField var renovation: Renovation? = null
}

/**
 * Setzt ein Bild zusammen: Raum mit allen Schatten, Tür, Schatten des Männchens, was dahinter steht, Bewegliches, was davor steht, Lampe.
 * Fertige Bilder decken alles Ruhige ab, gezeichnet wird nur, was sich bewegt oder etwas Bewegliches verdeckt.
 */
internal class ScenePainter(private val renderer: PartRenderer, private val closeUps: CloseUps) {
    private val drip = Drip()
    private val shadow = FloorShadow()
    private val marks = FloorMarks()
    private val layers = FigureLayers()
    private val taken = TakenParts()
    private val path = Contours()
    private val doorOpening = Contours()
    private val live = ArrayList<Part>(256)
    private val shadowParts = ArrayList<Part>(48)
    private val u = Point3()
    private val w = Point3()
    private val d = Point3()
    private val origin = Point3()

    fun paint(pen: Pen, s: Scenery, m: Moment, camera: Camera) {
        val view = camera.view
        closeUps.prepare(s, camera)
        paintFloor(pen, s, view, closeUps.floor, 1f)
        m.renovation?.let { r ->
            val u = min(1.0, r.progress * 1.2)
            paintFloor(pen, r.before, view, r.closeUp, (1 - u * u * (3 - 2 * u)).toFloat())
        }
        renderer.palette = s.palette
        renderer.prepare(view, camera.density)
        shadow.lamp = s.room.shadowLight
        paintDoor(pen, s, m)
        s.furnishing.dripY?.let { drip.paint(pen, view, camera.density, it, m.dripTime) }
        if (m.mode == SceneMode.BUILD) paintMarks(pen, s, m, camera) else if (m.hasMusic) paintStageLight(pen, s, m, view)
        val figure = m.figure
        taken.set(if (figure == null || figure.isHidden) null else figure.held)
        if (figure == null || figure.isHidden) {
            for (i in s.furnishing.exhibits.indices) if (s.furnishing.exhibits[i].id != m.drag?.liftedId) paintItem(pen, s, m, camera, i)
        } else {
            paintWithFigure(pen, s, m, camera, figure)
        }
        m.drag?.let { paintDragged(pen, s, it, camera) }
        paintAbove(pen, s, m, camera)
    }

    private val Drag.liftedId: Long? get() = if (isLifted) placed.id else null

    // Raum

    private fun paintFloor(pen: Pen, s: Scenery, view: Projection, closeUp: FloorPicture?, alpha: Float) {
        if (closeUp == null || closeUp.scale != view.scale || !closeUps.covers(closeUp, 1.0)) paintPicture(pen, s.floor, view, alpha)
        if (closeUp != null) paintPicture(pen, closeUp, view, alpha)
    }

    private fun paintPicture(pen: Pen, p: FloorPicture, view: Projection, alpha: Float) {
        val f = view.scale / p.scale
        paintImage(pen, p.image, view.originX + p.left * f, view.originY + p.top * f, f, alpha)
    }

    /** In Originalgröße auf ganze Bildpunkte gesetzt, damit nichts verwischt. */
    private fun paintImage(pen: Pen, image: io.github.paixent.gymtracker.core.gymengine.render.Image, x: Double, y: Double, f: Double, alpha: Float) {
        if (f == 1.0) {
            pen.image(image, floor(x + 0.5).toFloat(), floor(y + 0.5).toFloat(), image.width.toFloat(), image.height.toFloat(), alpha)
        } else {
            pen.image(image, x.toFloat(), y.toFloat(), (image.width * f).toFloat(), (image.height * f).toFloat(), alpha)
        }
    }

    private fun paintDoor(pen: Pen, s: Scenery, m: Moment) {
        val before = m.renovation?.takeIf { it.progress < 0.45 }?.before ?: s
        val open = m.doorway
        val turn = radians(100 * open * open * (3 - 2 * open))
        val c = cos(turn)
        val n = sin(turn)
        val tilt = if (before.hasOldDoor) DOOR_TILT else 0.0
        val e = cos(tilt)
        val f = sin(tilt)
        u.set(c, -n, 0.0)
        w.set(n * e, c * e, -f)
        d.set(n * f, c * f, e)
        origin.set(0.052, s.room.door.fromY, 0.0)
        for (p in before.doorLeaf) {
            p.place(u, w, d, origin)
            renderer.update(p)
        }
        renderer.draw(pen, before.doorLeaf)
    }

    private fun paintMarks(pen: Pen, s: Scenery, m: Moment, camera: Camera) {
        val view = camera.view
        marks.paintGrid(pen, view, s.room.size, s.room.door, s.room.style, camera.density)
        val drag = m.drag
        if (drag != null && drag.isLifted && !drag.isSettling) {
            marks.paintDrag(pen, view, drag, s.palette, camera.density)
            return
        }
        val chosen = s.furnishing.find(m.selected) ?: return
        var at = chosen.footprint
        if (drag != null && drag.isSettling && drag.exhibit === chosen) at = Footprint(drag.x, drag.y, at.width, at.depth)
        marks.paintSelection(pen, view, at, s.palette, m.isRefused, camera.density)
    }

    private fun paintStageLight(pen: Pen, s: Scenery, m: Moment, view: Projection) {
        val speakers = s.furnishing.speakers
        for (i in speakers.indices) {
            val speaker = speakers[i].speaker!!
            if (!speaker.hasStageLight) continue
            path.clear()
            path.addFloor(view, s.room.size)
            pen.beginClip(path)
            speaker.paintStageLight(pen, view, m.beat, s.glow)
            pen.endClip()
        }
    }

    // Geräte

    private fun paintItem(pen: Pen, s: Scenery, m: Moment, camera: Camera, i: Int) {
        s.furnishing.exhibits[i].rest()
        paintSprite(pen, s, m, camera, i, isFull = true)
    }

    private fun paintSprite(pen: Pen, s: Scenery, m: Moment, camera: Camera, i: Int, isFull: Boolean) {
        val e = s.furnishing.exhibits[i]
        val view = camera.view
        if (!closeUps.isVisible(e.area, view)) return
        val sprite = s.sprites[i].pick(isFull, taken.tagsOf(e), view.scale, !camera.isMoving, closeUps)
        paintSprite(pen, sprite, e.footprint.x, e.footprint.y, view, 0.0, 1f)
        if (m.hasMusic) e.speaker?.paintFront(pen, view, s.palette, m.beat, s.lampColor)
    }

    private fun paintSprite(pen: Pen, sprite: Sprite, x: Double, y: Double, view: Projection, up: Double, alpha: Float) {
        val f = view.scale / sprite.scale
        paintImage(pen, sprite.image, view.x(x, y) + sprite.offsetX * f, view.y(x, y, up) + sprite.offsetY * f, f, alpha)
    }

    private fun paintDragged(pen: Pen, s: Scenery, drag: Drag, camera: Camera) {
        if (!drag.isLifted) return
        val i = s.furnishing.exhibits.indexOfFirst { it.id == drag.placed.id }
        if (i < 0) return
        val sprite = s.sprites[i].pick(true, null, camera.view.scale, false, closeUps)
        paintSprite(pen, sprite, drag.x, drag.y, camera.view, if (drag.isSettling) 0.0 else LIFTED_BY, if (drag.check == PlaceCheck.OK) 1f else 0.72f)
    }

    // Männchen

    private fun paintWithFigure(pen: Pen, s: Scenery, m: Moment, camera: Camera, figure: FigureState) {
        val view = camera.view
        val exhibits = s.furnishing.exhibits
        val rig = s.rig
        val hips = figure.pose.hips
        var used: Exhibit? = null
        for (i in exhibits.indices) if (exhibits[i].machine === figure.machine) used = exhibits[i]
        used?.isMoved = true
        rig.pose(figure, m.seconds, brightnessAt(s, hips))
        val parts = rig.parts
        for (i in parts.indices) renderer.update(parts[i])
        val isAtDoor = hips.x < 0.5
        renderer.doorway = if (isAtDoor) opening(s, view) else null
        for (i in parts.indices) parts[i].isBehindDoor = isAtDoor && parts[i].center.x < 0.06
        collectShadowParts(s)
        if (!isAtDoor || hips.x > 0) shadow.paint(pen, view, shadowParts, s.room.shadowStrength * 0.85, s.floorArea)
        live.clear()
        live.addAll(parts)
        layers.sort(exhibits, used, rig.joints, hips, parts, view)
        val lifted = m.drag?.liftedId
        for (i in exhibits.indices) {
            if (exhibits[i].id == lifted) continue
            when (layers[i]) {
                Layer.FREE, Layer.BEHIND -> paintItem(pen, s, m, camera, i)
                Layer.MIXED -> mix(pen, s, m, camera, i, exhibits[i] === used)
                Layer.IN_FRONT -> Unit
            }
        }
        renderer.draw(pen, live)
        renderer.doorway = null
        for (i in exhibits.indices) if (layers[i] == Layer.IN_FRONT && exhibits[i].id != lifted) paintItem(pen, s, m, camera, i)
    }

    private fun brightnessAt(s: Scenery, hips: Point3): Double {
        val lamp = if (s.room.style == RoomStyle.KELLER) max(0.84, s.room.lamp.brightnessAt(hips.x, hips.y)) else 1.0
        return if (hips.x < 0.3) lamp * (0.35 + 0.65 * (hips.x + 0.9) / 1.2).coerceIn(0.3, 1.0) else lamp
    }

    private fun opening(s: Scenery, view: Projection): Contours {
        val f = view.scale / FlatPainter.ROOM_SCALE
        val points = s.room.opening
        doorOpening.clear()
        for (i in 0 until points.size / 2) doorOpening.point((points[2 * i] * f + view.originX).toFloat(), (points[2 * i + 1] * f + view.originY).toFloat())
        doorOpening.endContour()
        return doorOpening
    }

    private fun collectShadowParts(s: Scenery) {
        shadowParts.clear()
        shadowParts.addAll(s.rig.figure.shadowParts)
        val parts = s.rig.parts
        for (i in parts.indices) {
            val p = parts[i]
            if (!p.isFigure && p.role != Role.GRIP && p.role != Role.STACK && p.role != Role.STACK_GAP) shadowParts += p
        }
    }

    /** Das Gerät berührt das Männchen: Bewegliches wird mit dem Körper sortiert, Festes nur, wo es etwas verdeckt. */
    private fun mix(pen: Pen, s: Scenery, m: Moment, camera: Camera, i: Int, isUsed: Boolean) {
        val e = s.furnishing.exhibits[i]
        paintSprite(pen, s, m, camera, i, isFull = false)
        if (!isUsed) {
            e.rest()
            val moving = e.machine.moving
            for (j in moving.indices) {
                renderer.update(moving[j])
                live += moving[j]
            }
        }
        e.updateFixed(renderer, camera.view)
        paintShadowOn(pen, s, e, camera.view)
        e.addCovering(live, renderer, taken)
    }

    /** Schatten des Männchens auf Matte, Band, Ringboden, Scheiben und Box. */
    private fun paintShadowOn(pen: Pen, s: Scenery, e: Exhibit, view: Projection) {
        val surface = SURFACES[e.machine.item] ?: return
        val joints = s.rig.joints
        if (e.machine.item == Equipment.SPRUNGBOX && min(joints.left.ankle.z, joints.right.ankle.z) <= surface.height) return
        if (e.machine.item == Equipment.LANGHANTEL && e.machine.level < 2) return
        val a = e.machine.placement.point(surface.x0, surface.y0, 0.0, u)
        val b = e.machine.placement.point(surface.x1, surface.y1, 0.0, w)
        val area = FloorArea(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
        shadow.paint(pen, view, shadowParts, s.room.shadowStrength * 0.8, area, surface.height)
    }

    // Darüber

    private fun paintAbove(pen: Pen, s: Scenery, m: Moment, camera: Camera) {
        val view = camera.view
        val r = m.renovation
        val dark = (1 - m.bulb) * 0.2 + if (r != null && r.isNewLight) 0.3 * max(0.0, 1 - r.progress * 1.6) else 0.0
        if (dark > 0.004) {
            outlineRoom(s, view)
            pen.fill(path, DARKNESS, dark.toFloat())
        }
        paintLamp(pen, s, m, view)
        if (m.hasMusic && m.mode != SceneMode.BUILD) {
            val speakers = s.furnishing.speakers
            for (i in speakers.indices) speakers[i].speaker!!.paintNotes(pen, view, s.palette, m.beat, m.beatSeconds)
        }
        r?.dust?.paint(pen, view, r.progress)
    }

    private fun outlineRoom(s: Scenery, view: Projection) {
        val width = s.room.size.width.toDouble()
        val depth = s.room.size.depth.toDouble()
        fun point(x: Double, y: Double, z: Double) = path.point(view.x(x, y).toFloat(), view.y(x, y, z).toFloat())
        path.clear()
        point(0.0, 0.0, WALL_HEIGHT)
        point(width, 0.0, WALL_HEIGHT)
        point(width, 0.0, 0.0)
        point(width, depth, 0.0)
        point(0.0, depth, 0.0)
        point(0.0, depth, WALL_HEIGHT)
        path.endContour()
    }

    private fun paintLamp(pen: Pen, s: Scenery, m: Moment, view: Projection) {
        val old = m.renovation?.takeIf { it.progress < 0.35 }?.before?.lamp
        val lamp = old ?: closeUps.lamp ?: s.lamp ?: return
        val f = view.scale / lamp.scale
        val x = s.room.lamp.hookX * view.scale + view.originX - lamp.radius * f
        val y = s.room.lamp.hookY * view.scale + view.originY - lamp.above * f
        val alpha = if (m.mode == SceneMode.BUILD) 0.35f else 1f
        paintImage(pen, lamp.image, x, y, f, alpha)
        lamp.glow?.let { paintImage(pen, it, x, y, f, alpha * m.bulb.toFloat()) }
    }

    private class Surface(val height: Double, val x0: Double, val y0: Double, val x1: Double, val y1: Double)

    private companion object {
        /** Die alte Tür hängt nur noch an einem Scharnier. */
        val DOOR_TILT = radians(2.4)
        const val DARKNESS = 0x050803

        /** So hoch schwebt ein Gerät am Finger. */
        const val LIFTED_BY = 0.1

        /** Flächen auf Geräten, die einen Schatten auffangen. */
        val SURFACES = mapOf(
            Equipment.MATTE to Surface(0.036, 0.1, 0.1, 1.93, 0.9),
            Equipment.LANGHANTEL to Surface(0.031, 0.03, 0.03, 2.97, 0.97),
            Equipment.LAUFBAND to Surface(0.236, 0.78, 0.24, 2.84, 0.76),
            Equipment.BOXRING to Surface(0.321, 0.08, 0.08, 3.55, 3.92),
            Equipment.SPRUNGBOX to Surface(0.601, 0.1, 0.1, 0.9, 0.9),
        )
    }
}
