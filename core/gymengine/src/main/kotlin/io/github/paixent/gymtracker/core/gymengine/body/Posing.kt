package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.HandRail
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseFrame
import io.github.paixent.gymtracker.core.gymengine.exercise.PosePair
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseValues
import io.github.paixent.gymtracker.core.gymengine.geometry.Placement
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bringt die Zahlen einer Übung in den Raum, passend zur Körpergröße. Hält nur Zwischenspeicher, legt also in der Bildschleife nichts an.
 */
internal class Posing(val shape: BodyShape) {
    private val pair = PosePair()
    private val torso = Torso()
    private val point = Point3()
    private val shoulder = Point3()
    private val elbow = Point3()
    private val wrist = Point3()

    /** Werte der linken Seite aus dem letzten [pose]. */
    val values: PoseValues get() = pair.left

    /** Haltung von [exercise] zum Zeitpunkt [phase], gezählt in Wiederholungen. [place] ist das Gerät, null im freien Raum. */
    fun pose(exercise: Exercise, phase: Double, frame: PoseFrame, place: Placement?, out: WorldPose): WorldPose {
        exercise.sample(phase, pair)
        return toWorld(frame, place, exercise.handRail, out)
    }

    /** Einzelne feste Haltung. */
    fun pose(values: PoseValues, frame: PoseFrame, place: Placement?, out: WorldPose): WorldPose {
        pair.set(values)
        return toWorld(frame, place, null, out)
    }

    private fun toWorld(frame: PoseFrame, place: Placement?, rail: HandRail?, out: WorldPose): WorldPose {
        val p = pair.left
        out.yaw = frame.yaw + (place?.yaw ?: 0.0)
        fit(frame, place, p.hipsForward, p.hipsSide, p.hipsUp, out.hips)
        out.lean = p.lean
        out.bend = p.bend
        out.twist = p.twist
        out.head = p.head
        out.ground = if (p.isInTheAir) WorldPose.IN_THE_AIR else frame.z
        torso.set(out, shape)
        for (side in -1..1 step 2) aim(pair.side(side), side, frame, place, rail, out)
        return out
    }

    /** Punkt der Haltung im Raum, von der Höhe der Stütze aus auf die Körpergröße gebracht. */
    private fun fit(f: PoseFrame, place: Placement?, forward: Double, side: Double, up: Double, out: Point3) {
        val z = shape.size
        inRoom(f, place, forward * z, side * z, f.support + (up - f.support) * z, out)
    }

    private fun inRoom(f: PoseFrame, place: Placement?, forward: Double, side: Double, up: Double, out: Point3) {
        out.setTurned(f.yaw, forward, side, up)
        out.set(out.x + f.x, out.y + f.y, out.z + f.z)
        place?.point(out, out)
    }

    private fun aim(q: PoseValues, side: Int, frame: PoseFrame, place: Placement?, rail: HandRail?, out: WorldPose) {
        val z = shape.size
        val n = q.numbers
        val limb = out.limb(side)
        val footForward = n[PoseValues.FOOT]
        val footSide = n[PoseValues.FOOT + 1] * side
        val footUp = n[PoseValues.FOOT + 2]
        if (frame.isHanging) {
            fit(frame, place, footForward, footSide, footUp, limb.foot)
        } else {
            inRoom(frame, place, footForward * z, footSide * z, footUp * z, limb.foot)
        }
        limb.footYaw = out.yaw + q.toes * side
        limb.pitch = q.pitch
        limb.hasGround = false
        turned(q, PoseValues.KNEE, side, out.yaw, limb.knee)
        if (rail != null) {
            rail.at(pair.left, side, limb.hand)
            place?.point(limb.hand, limb.hand)
            turned(q, PoseValues.ELBOW, side, out.yaw, limb.elbow)
        } else if (q.hasHand) {
            val forward = n[PoseValues.HAND]
            val away = n[PoseValues.HAND + 1] * side
            val up = n[PoseValues.HAND + 2]
            if (frame.isHandOnChest) torso.point(forward, away, up, z, limb.hand) else fit(frame, place, forward, away, up, limb.hand)
            turned(q, PoseValues.ELBOW, side, out.yaw, limb.elbow)
        } else {
            hangArm(torso, out.yaw, side, n[PoseValues.ARM], n[PoseValues.ARM + 1], n[PoseValues.ARM + 2], limb)
        }
        limb.hasGrip = q.isHammerGrip || q.hasGrip
        if (q.isHammerGrip) {
            torso.shoulder(side, shape, shoulder)
            Joints.bendLimb(shoulder, limb.hand, shape.bones.upperArm * z, shape.bones.forearm * z, limb.elbow, elbow, wrist)
            limb.grip.cross(point.difference(limb.hand, elbow).normalize(), torso.hipSide).normalize()
        } else if (q.hasGrip) {
            turned(q, PoseValues.GRIP, side, out.yaw, limb.grip)
            limb.grip.normalize()
        }
    }

    private fun turned(q: PoseValues, slot: Int, side: Int, yaw: Double, out: Point3) {
        val n = q.numbers
        out.setTurned(yaw, n[slot], n[slot + 1] * side, n[slot + 2])
    }

    /** Arm über Winkel: [flexed] nach vorne, [abducted] zur Seite, [bent] im Ellbogen. */
    fun hangArm(torso: Torso, yaw: Double, side: Int, flexed: Double, abducted: Double, bent: Double, out: LimbTarget) {
        val f = radians(flexed)
        val a = radians(abducted)
        val e = radians(bent)
        val z = shape.size
        val down = elbow.setTurned(yaw, cos(a) * sin(f), sin(a) * side, -cos(a) * cos(f))
        val forward = wrist.setTurned(yaw, cos(f), 0.0, sin(f))
        torso.shoulder(side, shape, shoulder)
        out.hand.along(shoulder, down, shape.bones.upperArm * z)
        point.set(down.x * cos(e) + forward.x * sin(e), down.y * cos(e) + forward.y * sin(e), down.z * cos(e) + forward.z * sin(e))
        out.hand.along(out.hand, point, shape.bones.forearm * z)
        // der Ellbogen zeigt dorthin, wo der Oberarm neben der Linie Schulter bis Hand liegt
        point.difference(out.hand, shoulder).normalize()
        out.elbow.along(down, point, -(down dot point))
        if (out.elbow.length < 0.03) out.elbow.setTurned(yaw, -1.0, 0.0, 0.0) else out.elbow.normalize()
    }

    /** Beide Hände halten etwas vor dem Körper, eine Kettlebell hängt dabei tiefer. */
    fun holdInFront(pose: WorldPose, isKettlebell: Boolean) {
        torso.set(pose, shape)
        for (side in -1..1 step 2) {
            val limb = pose.limb(side)
            if (isKettlebell) torso.point(0.2, 0.035 * side, -0.64, shape.size, limb.hand) else torso.point(0.3, 0.085 * side, -0.4, shape.size, limb.hand)
            limb.elbow.set(torso.upperForward).scale(-0.8)
            limb.elbow.along(limb.elbow, torso.chestSide, 0.5 * side)
            limb.elbow.along(limb.elbow, torso.upperUp, -0.5)
            limb.grip.set(if (isKettlebell) torso.chestSide else torso.upperUp)
            limb.hasGrip = true
        }
    }
}
