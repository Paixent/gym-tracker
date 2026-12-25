package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.Body
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Stellt das Männchen, die Dinge in seinen Händen und die beweglichen Teile seines Geräts zu einer Haltung zusammen.
 * Alle Teile gibt es einmal, sie werden je Bild nur bewegt.
 */
internal class FigureRig(style: RoomStyle, body: Body, hasLongTrousers: Boolean) {
    @JvmField val shape = BodyShape.of(body)
    @JvmField val figure = Figure(shape, hasLongTrousers)
    @JvmField val joints = Joints()

    /** Alle beweglichen Teile des letzten Bilds. */
    @JvmField val parts = ArrayList<Part>(96)

    private val tools = HandTools(style == RoomStyle.KELLER)
    private val drive = MachineDrive(shape)
    private val headTrail = HeadTrail()
    private var brightness = 1.0

    private val drag = Point3()
    private val hands = Point3()
    private val u = Point3()
    private val w = Point3()
    private val d = Point3()
    private val origin = Point3()
    private val end = Point3()

    /** [seconds] seit dem letzten Bild, 0 für ein stehendes Bild. */
    fun pose(s: FigureState, seconds: Double, brightness: Double) {
        this.brightness = brightness
        parts.clear()
        val j = joints.solve(s.pose, shape)
        val isTurning = s.turnFromShelf >= 0
        // eine Kettlebell, die gerade gegriffen wird, hält das Bild kurz an
        val isKettlebellTurning = isTurning && s.hold == Hold.KETTLEBELL
        if (shape.hasPonytail) headTrail.follow(j.head, if (isKettlebellTurning) 0.0 else seconds, drag)
        figure.pose(j, drag)
        for (i in figure.parts.indices) add(figure.parts[i])
        j.handsCenter(hands)
        val hold = s.hold
        if (hold != null) placeTool(s, hold, isTurning)
        val machine = s.machine
        if (machine != null) {
            drive.drive(s, machine, j, hands)
            if (hold == Hold.ROPE) placeRopeEnds()
            for (i in machine.moving.indices) parts += machine.moving[i]
        }
    }

    /** Baut die üblichen Gewichte schon jetzt statt mitten in der Bewegung. */
    fun warmUp() {
        tools.dumbbell(SINGLE_DUMBBELL, 0)
        for (side in -1..1 step 2) tools.dumbbell(DUMBBELL, side)
        for (level in listOf(1, 3)) tools.kettlebell(level)
    }

    private fun add(part: Part) {
        part.brightness = brightness
        parts += part
    }

    private fun add(tool: HandTool) {
        for (p in tool.parts) add(p)
    }

    private fun placeTool(s: FigureState, hold: Hold, isTurning: Boolean) {
        val j = joints
        when (hold) {
            Hold.DUMBBELLS -> {
                placeDumbbell(tools.dumbbell(s.held?.radiusRight ?: DUMBBELL, -1), j.right.wrist, j.right.grip)
                placeDumbbell(tools.dumbbell(s.held?.radiusLeft ?: DUMBBELL, 1), j.left.wrist, j.left.grip)
            }
            Hold.GOBLET -> placeDumbbell(singleDumbbell(s), j.torso.point(0.29, 0.0, -0.2, shape.size, origin), j.torso.upperUp)
            Hold.ONE_DUMBBELL -> placeSingleDumbbell(s, isTurning)
            Hold.KETTLEBELL, Hold.KETTLEBELL_GOBLET, Hold.KETTLEBELL_ONE_HAND -> placeKettlebell(s, hold)
            Hold.GLOVES -> {
                placeGlove(tools.rightGlove, j.right)
                placeGlove(tools.leftGlove, j.left)
            }
            Hold.JUMP_ROPE -> placeJumpRope(s)
            Hold.CUP -> if (s.holdsCup) {
                origin.along(j.left.wrist, j.torso.forward, 0.055)
                tools.cup.placeAlong(origin, end.along(origin, j.left.grip, 1.0))
                add(tools.cup)
            }
            Hold.BAR, Hold.BAR_ON_BACK, Hold.ROPE, Hold.HANDLES -> Unit
        }
    }

    private fun singleDumbbell(s: FigureState) = tools.dumbbell(s.held?.radiusRight ?: SINGLE_DUMBBELL, 0)

    private fun placeDumbbell(tool: HandTool, at: Point3, along: Point3) {
        tool.placeAlong(at, end.along(at, along, 1.0))
        add(tool)
    }

    private fun placeSingleDumbbell(s: FigureState, isTurning: Boolean) {
        val e = s.exercise
        val up = joints.torso.upperUp
        val shelf = s.held?.axis
        when {
            isTurning && shelf != null -> u.mix(shelf, up, s.turnFromShelf).normalize()
            e == null -> u.set(up)
            else -> e.weightAxis?.of(joints, u) ?: u.set(0.0, 0.0, 1.0)
        }
        placeDumbbell(singleDumbbell(s), origin.along(hands, u, e?.weightDrop ?: 0.0), u)
    }

    /** [d] zeigt von der Kugel zum Griff, [u] liegt im Griff. */
    private fun placeKettlebell(s: FigureState, hold: Hold) {
        val j = joints
        val rack = s.exercise?.kettlebellAxis
        if (hold == Hold.KETTLEBELL_ONE_HAND) {
            origin.set(j.right.wrist)
            u.set(j.right.grip)
            if (rack != null) rack.of(j, d) else d.difference(j.right.elbow, j.right.wrist)
        } else {
            origin.set(hands)
            u.set(j.torso.chestSide)
            if (hold == Hold.KETTLEBELL_GOBLET) {
                d.set(j.torso.upperUp)
                origin.along(origin, d, 0.1)
            } else if (rack != null) {
                rack.of(j, d)
            } else {
                d.difference(j.torso.shoulders, hands)
            }
        }
        d.normalize()
        u.along(u, d, -(u dot d)).normalize()
        w.cross(d, u)
        val tool = tools.kettlebell(s.held?.level ?: 1)
        for (p in tool.parts) p.place(u, w, d, origin)
        add(tool)
    }

    private fun placeGlove(glove: HandTool, side: SideJoints) {
        d.difference(side.wrist, side.elbow).normalize()
        glove.placeAlong(side.wrist, end.along(side.wrist, d, 1.0))
        add(glove)
    }

    /** Das Seil dreht sich einmal je Wiederholung um die Hände. */
    private fun placeJumpRope(s: FigureState) {
        val rope = tools.jumpRope
        val angle = radians(-140 - 360 * s.phase)
        val forward = joints.torso.forward
        d.set(forward.x * cos(angle), forward.y * cos(angle), forward.z * cos(angle) + sin(angle))
        val floor = if (s.pose.ground > -5) s.pose.ground else 0.0
        val depth = max(0.2, hands.z - floor - 0.02)
        origin.set(joints.right.wrist)
        val n = HandTools.ROPE_PIECES
        for (i in 0 until n) {
            end.mix(joints.right.wrist, joints.left.wrist, (i + 1.0) / n)
            end.along(end, d, depth * HandTools.ROPE_SAG[i + 1])
            rope.parts[i].placeAlong(origin, end, 1.0)
            origin.set(end)
        }
        add(rope)
    }

    private fun placeRopeEnds() {
        placeRopeEnd(tools.leftRope, joints.left)
        placeRopeEnd(tools.rightRope, joints.right)
    }

    private fun placeRopeEnd(rope: HandTool, side: SideJoints) {
        end.along(side.wrist, side.grip, if (side.grip.z < 0) 0.07 else -0.07)
        rope.parts[0].placeAlong(drive.ropeKnot, end, 1.0)
        add(rope)
    }

    private companion object {
        /** Radien, wenn die Hantel aus keinem Regal kommt. */
        const val DUMBBELL = 0.122
        const val SINGLE_DUMBBELL = 0.13
    }
}

/** Merkt sich, wo der Kopf gerade noch war. Der Zopf hängt dem Kopf dadurch nach. */
internal class HeadTrail {
    private val points = Array(CAPACITY) { Point3() }
    private val times = DoubleArray(CAPACITY)
    private var first = 0
    private var count = 0
    private var now = 0.0

    /** Schreibt nach [drag], wo der Kopf vor einem Augenblick war, gemessen von [head]. */
    fun follow(head: Point3, seconds: Double, drag: Point3) {
        now += seconds
        if (seconds <= 0) count = 0
        if (count == CAPACITY) drop()
        val last = (first + count) % CAPACITY
        points[last].set(head)
        times[last] = now
        count++
        while (count > 2 && times[(first + 1) % CAPACITY] < now - DELAY) drop()
        drag.difference(points[first], head)
        val l = drag.length
        if (l > LONGEST) drag.scale(LONGEST / l)
    }

    private fun drop() {
        first = (first + 1) % CAPACITY
        count--
    }

    private companion object {
        const val CAPACITY = 64
        const val DELAY = 0.09
        const val LONGEST = 0.14
    }
}
