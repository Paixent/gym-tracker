package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.geometry.mixDegrees

/** Wohin Hand und Fuß einer Seite sollen, im Raum. */
internal class LimbTarget {
    @JvmField val hand = Point3()

    /** Richtung, in die der Ellbogen zeigt. */
    @JvmField val elbow = Point3()

    /** Richtung der Stange in der Faust. Gilt nur mit [hasGrip], sonst folgt die Faust dem Unterarm. */
    @JvmField val grip = Point3()
    @JvmField var hasGrip = false

    @JvmField val foot = Point3()
    @JvmField var footYaw = 0.0

    /** Neigung des Fußes, über 0 ist die Ferse oben. */
    @JvmField var pitch = 0.0
    @JvmField val knee = Point3()

    /** Höhe des Bodens unter diesem Fuß, sonst gilt [WorldPose.ground]. */
    @JvmField var ground = 0.0
    @JvmField var hasGround = false

    fun set(o: LimbTarget) {
        setArm(o)
        foot.set(o.foot)
        footYaw = o.footYaw
        pitch = o.pitch
        knee.set(o.knee)
        ground = o.ground
        hasGround = o.hasGround
    }

    fun setArm(o: LimbTarget) {
        hand.set(o.hand)
        elbow.set(o.elbow)
        grip.set(o.grip)
        hasGrip = o.hasGrip
    }

    fun setGrip(x: Double, y: Double, z: Double) {
        grip.set(x, y, z)
        hasGrip = true
    }

    fun mix(a: LimbTarget, b: LimbTarget, t: Double) {
        if (a.hasGrip && b.hasGrip) {
            // die Stange hat keine Richtung, darum auf dem kürzeren Weg drehen
            val s = if ((a.grip dot b.grip) < 0) -1 else 1
            setGrip(mix(a.grip.x, b.grip.x * s, t), mix(a.grip.y, b.grip.y * s, t), mix(a.grip.z, b.grip.z * s, t))
            grip.normalize()
        } else {
            val from = if (t < 0.5) a else b
            grip.set(from.grip)
            hasGrip = from.hasGrip
        }
        foot.mix(a.foot, b.foot, t)
        footYaw = mixDegrees(a.footYaw, b.footYaw, t)
        pitch = mix(a.pitch, b.pitch, t)
        knee.mix(a.knee, b.knee, t)
        hand.mix(a.hand, b.hand, t)
        elbow.mix(a.elbow, b.elbow, t)
        hasGround = false
    }
}

/** Haltung im Raum, noch ohne Gelenke. Wird überschrieben statt neu angelegt. */
internal class WorldPose {
    @JvmField var yaw = 0.0
    @JvmField val hips = Point3()

    /** Neigung des Oberkörpers nach vorne in Grad. */
    @JvmField var lean = 0.0

    /** Rundung des Rückens, über 0 nach vorne. */
    @JvmField var bend = 0.0
    @JvmField var twist = 0.0
    @JvmField var head = 0.0

    /** Höhe des Bodens, tiefer kommt keine Sohle. [IN_THE_AIR] schaltet das ab. */
    @JvmField var ground = 0.0
    @JvmField val right = LimbTarget()
    @JvmField val left = LimbTarget()

    /** [side] -1 rechts, 1 links. */
    fun limb(side: Int): LimbTarget = if (side < 0) right else left

    fun set(o: WorldPose): WorldPose {
        yaw = o.yaw
        hips.set(o.hips)
        lean = o.lean
        bend = o.bend
        twist = o.twist
        head = o.head
        ground = o.ground
        right.set(o.right)
        left.set(o.left)
        return this
    }

    fun copy(): WorldPose = WorldPose().set(this)

    /** Haltung zwischen [a] und [b]. Darf eine von beiden selbst sein. */
    fun mix(a: WorldPose, b: WorldPose, t: Double): WorldPose {
        yaw = mixDegrees(a.yaw, b.yaw, t)
        hips.mix(a.hips, b.hips, t)
        lean = mix(a.lean, b.lean, t)
        bend = mix(a.bend, b.bend, t)
        twist = mix(a.twist, b.twist, t)
        head = mix(a.head, b.head, t)
        ground = mix(a.ground, b.ground, t)
        right.mix(a.right, b.right, t)
        left.mix(a.left, b.left, t)
        return this
    }

    companion object {
        const val IN_THE_AIR = -9.0
    }
}
