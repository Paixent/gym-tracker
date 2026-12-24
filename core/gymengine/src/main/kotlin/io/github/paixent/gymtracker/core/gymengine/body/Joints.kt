package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Rumpf aus zwei Hälften mit ihren Achsen im Raum. */
internal class Torso {
    @JvmField val hips = Point3()
    @JvmField val waist = Point3()

    /** Mitte zwischen den Schultern. */
    @JvmField val shoulders = Point3()
    @JvmField val lowerUp = Point3()
    @JvmField val lowerForward = Point3()
    @JvmField val upperUp = Point3()
    @JvmField val upperForward = Point3()

    /** Nach vorne und zur linken Schulter, mit der Drehung der Brust. */
    @JvmField val chestForward = Point3()
    @JvmField val chestSide = Point3()
    @JvmField val hipSide = Point3()
    @JvmField val forward = Point3()

    /** Richtet den Rumpf nach [pose] aus. Eine Rundung verschiebt die Schultern nicht, so bleiben auch die Hände, wo sie sind. */
    fun set(pose: WorldPose, shape: BodyShape): Torso {
        val bones = shape.bones
        val spine = bones.lowerSpine + bones.upperSpine
        val lower = radians(pose.lean - (pose.bend * bones.upperSpine) / spine)
        val upper = radians(pose.lean + (pose.bend * bones.lowerSpine) / spine)
        val twist = radians(pose.twist)
        val yaw = pose.yaw
        lowerUp.setTurned(yaw, sin(lower), 0.0, cos(lower))
        lowerForward.setTurned(yaw, cos(lower), 0.0, -sin(lower))
        upperUp.setTurned(yaw, sin(upper), 0.0, cos(upper))
        upperForward.setTurned(yaw, cos(upper), 0.0, -sin(upper))
        chestSide.setTurned(yaw, -sin(twist) * cos(upper), cos(twist), sin(twist) * sin(upper))
        chestForward.setTurned(yaw, cos(twist) * cos(upper), sin(twist), -cos(twist) * sin(upper))
        hipSide.setTurned(yaw, 0.0, 1.0, 0.0)
        forward.setTurned(yaw, 1.0, 0.0, 0.0)
        hips.set(pose.hips)
        waist.along(hips, lowerUp, bones.lowerSpine * shape.size)
        shoulders.along(waist, upperUp, bones.upperSpine * shape.size)
        return this
    }

    /** Punkt an der Brust: [forward] vor, [side] links und [up] über der Mitte zwischen den Schultern. */
    fun point(forward: Double, side: Double, up: Double, size: Double, out: Point3): Point3 = out
        .along(shoulders, upperForward, forward * size)
        .let { it.along(it, chestSide, side * size) }
        .let { it.along(it, upperUp, up * size) }

    fun shoulder(side: Int, shape: BodyShape, out: Point3): Point3 = out.along(shoulders, chestSide, shape.bones.shoulder * shape.size * side)
}

internal class SideJoints {
    @JvmField val shoulder = Point3()
    @JvmField val elbow = Point3()
    @JvmField val wrist = Point3()
    @JvmField val hip = Point3()
    @JvmField val knee = Point3()
    @JvmField val ankle = Point3()
    @JvmField val footForward = Point3()
    @JvmField val footSide = Point3()
    @JvmField val footUp = Point3()

    /** Richtung der Stange in der Faust. */
    @JvmField val grip = Point3()
}

/** Alle Gelenke im Raum. */
internal class Joints {
    @JvmField val torso = Torso()
    @JvmField val headUp = Point3()
    @JvmField val headForward = Point3()
    @JvmField val neck = Point3()
    @JvmField val head = Point3()
    @JvmField val right = SideJoints()
    @JvmField val left = SideJoints()

    private val target = Point3()

    fun side(side: Int): SideJoints = if (side < 0) right else left

    /** Mitte zwischen den Händen. */
    fun handsCenter(out: Point3): Point3 = out.middle(left.wrist, right.wrist)

    fun solve(pose: WorldPose, shape: BodyShape): Joints {
        val z = shape.size
        torso.set(pose, shape)
        val a = radians(pose.head)
        headUp.setTurned(pose.yaw, sin(a), 0.0, cos(a))
        headForward.setTurned(pose.yaw, cos(a), 0.0, -sin(a))
        neck.along(torso.shoulders, torso.upperUp, 0.05 * z)
        head.along(torso.shoulders, torso.upperUp, 0.1 * z)
        head.along(head, headUp, 0.17 * z)
        solveSide(right, pose.right, pose.ground, shape, -1)
        solveSide(left, pose.left, pose.ground, shape, 1)
        return this
    }

    private fun solveSide(j: SideJoints, to: LimbTarget, ground: Double, shape: BodyShape, side: Int) {
        val z = shape.size
        val bones = shape.bones
        torso.shoulder(side, shape, j.shoulder)
        j.hip.along(torso.hips, torso.hipSide, bones.hip * z * side)
        bendLimb(j.shoulder, to.hand, bones.upperArm * z, bones.forearm * z, to.elbow, j.elbow, j.wrist)
        val pitchCos = cos(radians(to.pitch))
        val pitchSin = sin(radians(to.pitch))
        // die Sohle kommt nie unter den Boden
        val floor = if (to.hasGround) to.ground else ground
        val lowest = floor + max(0.2 * pitchSin, -0.1 * pitchSin) * z * shape.footSize + 0.1 * z * pitchCos - bones.ankle * z
        target.set(to.foot.x, to.foot.y, max(to.foot.z, lowest) + bones.ankle * z)
        bendLimb(j.hip, target, bones.thigh * z, bones.shin * z, to.knee, j.knee, j.ankle)
        val yawCos = cos(radians(to.footYaw))
        val yawSin = sin(radians(to.footYaw))
        j.footForward.set(yawCos * pitchCos, yawSin * pitchCos, -pitchSin)
        j.footUp.set(yawCos * pitchSin, yawSin * pitchSin, pitchCos)
        j.footSide.set(-yawSin, yawCos, 0.0)
        if (to.hasGrip) j.grip.set(to.grip) else j.grip.difference(j.wrist, j.elbow).normalize()
    }

    companion object {
        /**
         * Beugt Arm oder Bein so, dass es von [start] bis [target] reicht, höchstens bis es gestreckt ist.
         * Das Gelenk [joint] dazwischen zeigt nach [pole], [end] ist das Ende.
         */
        fun bendLimb(start: Point3, target: Point3, upper: Double, lower: Double, pole: Point3, joint: Point3, end: Point3) {
            var ux = target.x - start.x
            var uy = target.y - start.y
            var uz = target.z - start.z
            var d = sqrt(ux * ux + uy * uy + uz * uz)
            if (d != 0.0) {
                ux /= d
                uy /= d
                uz /= d
            }
            d = d.coerceAtMost(upper + lower - 0.004)
            val along = (upper * upper - lower * lower + d * d) / (2 * d)
            val out = sqrt(max(0.0, upper * upper - along * along))
            val k = pole.x * ux + pole.y * uy + pole.z * uz
            joint.set(pole.x - ux * k, pole.y - uy * k, pole.z - uz * k).normalize().scale(out)
            joint.set(start.x + ux * along + joint.x, start.y + uy * along + joint.y, start.z + uz * along + joint.z)
            end.set(start.x + ux * d, start.y + uy * d, start.z + uz * d)
        }
    }
}
