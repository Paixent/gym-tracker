package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.actor.Actor
import io.github.paixent.gymtracker.core.gymengine.actor.Stage
import io.github.paixent.gymtracker.core.gymengine.body.BodyShape
import io.github.paixent.gymtracker.core.gymengine.body.Passage
import io.github.paixent.gymtracker.core.gymengine.render.Images
import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.room.Flicker
import io.github.paixent.gymtracker.core.gymengine.scene.Camera
import io.github.paixent.gymtracker.core.gymengine.scene.CloseUps
import io.github.paixent.gymtracker.core.gymengine.scene.Drag
import io.github.paixent.gymtracker.core.gymengine.scene.Drip
import io.github.paixent.gymtracker.core.gymengine.scene.FingerTarget
import io.github.paixent.gymtracker.core.gymengine.scene.Fingers
import io.github.paixent.gymtracker.core.gymengine.scene.ItemFinder
import io.github.paixent.gymtracker.core.gymengine.scene.Moment
import io.github.paixent.gymtracker.core.gymengine.scene.Renovation
import io.github.paixent.gymtracker.core.gymengine.scene.ScenePainter
import io.github.paixent.gymtracker.core.gymengine.scene.Scenery
import io.github.paixent.gymtracker.core.gymengine.scene.SceneryBuilder
import io.github.paixent.gymtracker.core.gymengine.scene.SceneryRequest
import io.github.paixent.gymtracker.core.gymengine.scene.Speaker
import io.github.paixent.gymtracker.core.gymengine.scene.Workshop
import java.util.concurrent.Executor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Das ganze Gym im Bild: Raum, Geräte, Männchen, Musik und Umbau. Gehört einem Thread, nur das Backen der Bilder läuft auf [background].
 * Je Bild erst [advance], dann [paint], dann nach [wait] das nächste. [onChange] kommt aus beliebigen Threads und heißt: bitte neu zeichnen.
 */
class GymScene(images: Images, background: Executor, onChange: () -> Unit, private val onEvent: (SceneEvent) -> Unit) {
    private val builder = SceneryBuilder(images)
    private val workshop = Workshop(background, onChange)
    private val camera = Camera()
    private val renderer = PartRenderer(NO_COLORS)
    private val closeUps = CloseUps(workshop, builder)
    private val painter = ScenePainter(renderer, closeUps)
    private val finder = ItemFinder(renderer)
    private val actor = Actor(BodyShape.of(Body.MANN), onEvent)
    private val moment = Moment()
    private var scenery: Scenery? = null
    private var stage: Stage? = null

    private var layout: GymLayout? = null
    private var style = RoomStyle.KELLER
    private var accent = DEFAULT_ACCENT
    private var look = Look()
    private var isOutdated = false
    private var isBuilding = false

    private var music: Music? = null
    private var musicStart = 0.0
    private var refusedAt = -10.0
    private var now = -1.0

    /** Keine Bewegung, die nur Schmuck ist. */
    var isCalm = false

    /** Hier drin liegt schon ein Bild. */
    val isReady: Boolean get() = scenery != null

    private val fingers = Fingers(camera, Touch())

    // Was die App vorgibt

    fun resize(widthPixels: Int, heightPixels: Int, density: Double) {
        if (widthPixels <= 0 || heightPixels <= 0) return
        camera.resize(widthPixels, heightPixels, density)
        isOutdated = true
    }

    fun setGym(layout: GymLayout, style: RoomStyle, accent: Int, look: Look) {
        this.layout = layout
        this.style = style
        this.accent = accent
        this.look = look
        isOutdated = true
    }

    /** Null heißt: Das Männchen geht nach Hause. */
    fun setTraining(training: Training?) = actor.setTraining(training)

    fun setMusic(music: Music?) {
        if (music == this.music) return
        // ein neues Tempo macht im selben Takt weiter
        val beat = if (this.music == null) 0.0 else beat()
        this.music = music
        if (music != null) musicStart = now - beat * 60 / music.beatsPerMinute
    }

    fun setMode(mode: SceneMode) {
        if (mode == moment.mode) return
        fingers.cancel()
        moment.mode = mode
        if (mode == SceneMode.VIEW) moment.selected = null
    }

    fun select(id: Long?) {
        moment.selected = id
    }

    // Finger, Punkte in Bildpunkten, Zeiten in Sekunden

    fun fingerDown(id: Int, x: Float, y: Float, time: Double) = fingers.down(id, x / camera.density, y / camera.density, time)
    fun fingerMoved(id: Int, x: Float, y: Float, time: Double) = fingers.move(id, x / camera.density, y / camera.density, time)
    fun fingerUp(id: Int, time: Double) = fingers.up(id, time)
    fun cancelFingers() = fingers.cancel()

    // Bildschleife

    /** Rückt alles auf den Zeitpunkt [time] in Sekunden vor. */
    fun advance(time: Double) {
        val seconds = if (now < 0) 0.0 else (time - now).coerceIn(0.0, LONGEST_STEP)
        if (now < 0) musicStart += time - now
        now = time
        workshop.deliver()
        requestScenery()
        val s = scenery ?: return
        camera.advance(seconds, fingers.areDown, fingers.isGesture)
        val m = moment
        val plays = music
        m.seconds = seconds
        m.hasMusic = plays != null
        m.beat = if (isCalm) Speaker.STILL else beat()
        m.beatSeconds = if (plays == null) 0.0 else 60 / plays.beatsPerMinute
        m.dripTime = if (isCalm) Drip.STILL else now
        m.bulb = if (isCalm || s.room.bulbGlow == null) 1.0 else Flicker.brightness(now)
        m.isRefused = now - refusedAt < REFUSED_SECONDS
        actor.bounce.amount = if (plays != null && !isCalm && s.furnishing.speakers.isNotEmpty()) 0.5 + 0.5 * cos(m.beat * 2 * PI) else 0.0
        if (actor.isActive) actor.advance(seconds)
        m.figure = if (actor.isPresent) actor.state else null
        moveDoor(seconds)
        m.renovation?.let {
            if (it.progress >= 1) m.renovation = null else it.progress = min(1.0, it.progress + seconds / Renovation.SECONDS)
        }
    }

    fun paint(pen: Pen) {
        val s = scenery ?: return
        painter.paint(pen, s, moment, camera)
        moment.seconds = 0.0
    }

    /** Sekunden bis zum nächsten nötigen Bild: 0 so bald wie möglich, unendlich wenn nichts mehr passiert. */
    fun wait(): Double {
        val s = scenery ?: return Double.POSITIVE_INFINITY
        val m = moment
        val isBusy = camera.isMoving || m.drag?.isLifted == true || m.isRefused || m.renovation != null || isDoorMoving
        if (isBusy || actor.isActive) return 0.0
        if (isCalm) return Double.POSITIVE_INFINITY
        if (m.hasMusic && s.furnishing.speakers.isNotEmpty()) return SOFT_STEP
        var wait = Double.POSITIVE_INFINITY
        if (s.furnishing.dripY != null) wait = Drip().wait(now)
        if (s.room.bulbGlow != null) wait = min(wait, Flicker.wait(now))
        return max(wait, SOFT_STEP)
    }

    /** Das Bild folgt gerade dem Finger oder schwingt aus und soll so flüssig sein, wie der Bildschirm kann. */
    val isFollowingFinger: Boolean get() = fingers.areDown || camera.isMoving

    private fun beat(): Double = music?.let { (now - musicStart) * it.beatsPerMinute / 60 } ?: 0.0

    private var isDoorMoving = false

    private fun moveDoor(seconds: Double) {
        val figure = moment.figure
        val x = figure?.pose?.hips?.x ?: 0.0
        val isNear = figure != null && (figure.passage == Passage.ENTERING && x <= 0.85 || figure.passage == Passage.LEAVING && x < 1.6)
        val before = moment.doorway
        moment.doorway = if (isNear) min(1.0, before + seconds * 3.4) else max(0.0, before - seconds * 2.6)
        isDoorMoving = moment.doorway > 0
    }

    // Neue Bilder

    private fun requestScenery() {
        val layout = layout ?: return
        if (!isOutdated || isBuilding || !camera.hasSize) return
        isOutdated = false
        val drag = moment.drag
        val lifted = drag?.placed?.id?.takeIf { drag.isLifted && !drag.isSettling }
        val scale = camera.fitScaleOf(roomSize(layout.floorLevel)) * camera.density
        val request = SceneryRequest(layout, style, accent, look, lifted, scale, camera.density)
        if (request == scenery?.request) {
            settle()
            return
        }
        isBuilding = true
        workshop.order({ builder.build(request) }) {
            isBuilding = false
            arrive(it)
            requestScenery()
        }
    }

    private fun arrive(new: Scenery) {
        val old = scenery
        val m = moment
        val oldCloseUp = closeUps.floor
        scenery = new
        closeUps.setScenery(new)
        camera.setRoom(new.room.size)
        if (stage !== new.furnishing.stage) {
            stage = new.furnishing.stage
            actor.setStage(new.furnishing.stage)
        }
        actor.setBody(new.rig.shape)
        if (old != null && old.room !== new.room) {
            val isSamePlace = old.room.size == new.room.size && old.room.style == RoomStyle.KELLER && new.room.style == RoomStyle.KELLER
            val done = old.room.openJobs - new.room.openJobs
            m.renovation = if (isSamePlace && done.isNotEmpty()) Renovation(old, oldCloseUp, done, new, isCalm) else null
        }
        if (m.drag != null && new.furnishing.find(m.drag?.placed?.id) == null) m.drag = null
        if (new.request.lifted == null) settle()
    }

    /** Das Gerät steht jetzt auch auf den fertigen Bildern an seinem neuen Platz. */
    private fun settle() {
        if (moment.drag?.isSettling == true) moment.drag = null
    }

    private inner class Touch : FingerTarget {
        override fun grab(x: Double, y: Double): Boolean {
            val s = scenery
            if (moment.mode != SceneMode.BUILD || s == null || layout == null) return false
            if (moment.drag != null) return false
            val hit = finder.find(s, camera, x, y) ?: return false
            val f = hit.footprint
            moment.drag = Drag(hit, s.request.layout, s.room.size, camera.floorX(x, y) - f.x, camera.floorY(x, y) - f.y)
            return true
        }

        override fun startDragging() {
            val drag = moment.drag ?: return
            drag.isLifted = true
            isOutdated = true
            choose(drag.placed.id)
        }

        override fun dragTo(x: Double, y: Double) {
            moment.drag?.moveTo(camera.floorX(x, y), camera.floorY(x, y))
        }

        override fun drop(isCancelled: Boolean) {
            val drag = moment.drag ?: return
            if (drag.isSettling) return
            isOutdated = isOutdated || drag.isLifted
            if (isCancelled || !drag.isLifted || drag.check != PlaceCheck.OK || drag.cell == drag.home) {
                moment.drag = null
                if (isCancelled || drag.check == PlaceCheck.OK) return
                refusedAt = now
                onEvent(SceneEvent.Refused(drag.check))
                return
            }
            drag.settle()
            layout = layout?.let { l -> l.copy(items = l.items.map { if (it.id == drag.placed.id) it.copy(cell = drag.cell) else it }) }
            onEvent(SceneEvent.Moved(drag.placed.id, drag.cell, drag.placed.rotation))
        }

        override fun tap(x: Double, y: Double) {
            val id = scenery?.let { finder.find(it, camera, x, y) }?.id
            if (moment.mode == SceneMode.BUILD) choose(id) else if (id != null) onEvent(SceneEvent.ItemTapped(id))
        }

        private fun choose(id: Long?) {
            if (id == moment.selected) return
            moment.selected = id
            onEvent(SceneEvent.Selected(id))
        }
    }

    private companion object {
        /** Nach einer Pause geht es weiter, als wäre nichts gewesen. */
        const val LONGEST_STEP = 0.1

        /** Abstand der Bilder, wenn sich nur Musik, Tropfen oder Glühbirne bewegen. */
        const val SOFT_STEP = 0.03
        const val REFUSED_SECONDS = 0.42
        val NO_COLORS = io.github.paixent.gymtracker.core.gymengine.render.Palette(io.github.paixent.gymtracker.core.gymengine.render.materialsOf(RoomStyle.KELLER, DEFAULT_ACCENT))
    }
}
