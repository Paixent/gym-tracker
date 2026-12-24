package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.equipment.CableStation
import io.github.paixent.gymtracker.core.gymengine.equipment.LegPress
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.equipment.Pulldown
import io.github.paixent.gymtracker.core.gymengine.equipment.Rower
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.solid.Group
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Bewegt ein Gerät mit den Händen und Füßen des Männchens. */
internal class MachineDrive(private val shape: BodyShape) {
    /** Hier kommen die beiden Enden des Seils am Kabelzug zusammen. */
    @JvmField val ropeKnot = Point3()

    private val rest = Point3()
    private val hold = Point3()
    private val axis = Point3()
    private val direction = Point3()
    private val a = Point3()

    /** [hands] ist die Mitte zwischen den Händen. */
    fun drive(s: FigureState, m: Machine, j: Joints, hands: Point3) {
        val g = s.grab
        when (m.item) {
            Equipment.BRUSTPRESSE -> m.press(s.press)
            Equipment.LATZUG -> {
                m.placement.point(Pulldown.HANDLE.x, Pulldown.HANDLE.y, Pulldown.HANDLE.z, rest)
                hold.mix(rest, a.set(hands.x, hands.y, hands.z + 0.04), g)
                m.placement.direction(0.0, 1.0, 0.0, axis)
                m.placeBar(hold, barDirection(j, g))
                val pulley = Pulldown.PULLEY
                m.stretchTo(Group.CABLE, pulley.x, pulley.y, pulley.z, a.set(hold.x, hold.y, hold.z + 0.12))
                m.lift(Group.STACK, Group.STACK_GAP, max(0.0, Pulldown.HANDLE.z - hold.z) * 0.45, Machine.STACK_GAP_FROM)
            }
            Equipment.BEINPRESSE -> {
                val feet = a.middle(j.left.ankle, j.right.ankle)
                m.placement.inverse(feet, feet)
                val way = (feet.x - LegPress.SLED_X) * cos(LegPress.ANGLE) + (feet.z - LegPress.SLED_Z) * sin(LegPress.ANGLE) + 0.175
                m.slide(g * min(0.0, way))
            }
            Equipment.LAUFBAND -> m.runBelt(s.phase * (s.exercise?.belt ?: 0.0) / Machine.BELT_LENGTH)
            Equipment.SPINNING_RAD -> m.pedal(s.turn)
            Equipment.RUDERGERAET -> {
                m.placement.point(Rower.HANDLE.x, Rower.HANDLE.y, Rower.HANDLE.z, rest)
                hold.mix(rest, hands, g)
                m.placement.direction(0.0, 1.0, 0.0, axis)
                m.placeBar(hold, barDirection(j, g))
                m.placement.direction(-0.1, 0.0, 0.0, a)
                m.stretchTo(Group.CABLE, Rower.CABLE.x, Rower.CABLE.y, Rower.CABLE.z, a.add(hold))
                m.move(Group.SEAT, g * (m.placement.inverse(j.torso.hips, a).x - Rower.SEAT_X), 0.0, 0.0)
            }
            Equipment.POWER_RACK, Equipment.FLACHBANK, Equipment.LANGHANTEL -> driveBar(s, m, j, hands)
            Equipment.KABELZUG -> drivePulleys(s, m, j, hands)
            else -> m.rest()
        }
    }

    /** Von der Ruhelage [axis] zur Linie zwischen den Händen. */
    private fun barDirection(j: Joints, grab: Double): Point3 =
        turnTo(direction.difference(j.left.wrist, j.right.wrist).normalize(), grab)

    private fun turnTo(target: Point3, grab: Double): Point3 {
        if ((target dot axis) < 0) target.scale(-1.0)
        return direction.mix(axis, target, grab).normalize()
    }

    private fun driveBar(s: FigureState, m: Machine, j: Joints, hands: Point3) {
        val kind = s.exercise?.hold
        val isOnBack = kind == Hold.BAR_ON_BACK
        if (!m.has(Group.BAR) || !(isOnBack || kind == Hold.BAR)) {
            m.rest()
            return
        }
        m.placement.point(Machine.barRest(m.item), rest)
        val isOnFloor = m.item == Equipment.LANGHANTEL
        m.placement.direction(if (isOnFloor) 1.0 else 0.0, if (isOnFloor) 0.0 else 1.0, 0.0, axis)
        val target = if (isOnBack) j.torso.point(BACK_X, 0.0, BACK_Z, shape.size, a) else hands
        hold.mix(rest, target, s.grab)
        if (isOnFloor) hold.z = max(hold.z, rest.z)
        m.placeBar(hold, if (isOnBack) turnTo(direction.set(j.torso.chestSide), s.grab) else barDirection(j, s.grab))
    }

    private fun drivePulleys(s: FigureState, m: Machine, j: Joints, hands: Point3) {
        val e: Exercise? = s.exercise
        val isHeld = s.grab > 0.5 && e != null
        val hasRope = s.hold == Hold.ROPE
        for (tower in 0..1) {
            val height = e?.pulleyHeights?.get(tower) ?: 1.4
            val isUsed = isHeld && (if (tower == 0) e.usesLeftPulley else e.usesRightPulley)
            if (!isUsed || (hasRope && tower == 1 && e.usesLeftPulley)) {
                m.placePulley(tower, height, null, null, 0.0)
                continue
            }
            val hand: Point3
            val grip: Point3?
            if (hasRope) {
                m.placement.point(CableStation.x(tower), CableStation.Y + 0.1, height, a)
                ropeKnot.along(hands, a.difference(a, hands).normalize(), 0.15)
                hand = ropeKnot
                grip = null
            } else {
                val side = j.side(if ((tower == 0) == e.isCrossed) -1 else 1)
                hand = side.wrist
                grip = side.grip
            }
            m.placement.inverse(hand, a)
            val x = a.x - CableStation.x(tower)
            val y = a.y - CableStation.Y - 0.1
            val z = a.z - height
            m.placePulley(tower, height, hand, grip, (sqrt(x * x + y * y + z * z) - 0.35).coerceIn(0.0, 1.2))
        }
    }

    companion object {
        /** Hier liegt die Stange auf dem Rücken, gemessen von der Mitte zwischen den Schultern. */
        const val BACK_X = -0.15
        const val BACK_Z = 0.035
    }
}
