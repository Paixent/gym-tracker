package io.github.paixent.gymtracker.core.gymengine.actor

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.body.HeldThing
import io.github.paixent.gymtracker.core.gymengine.body.Posing
import io.github.paixent.gymtracker.core.gymengine.body.WorldPose
import io.github.paixent.gymtracker.core.gymengine.equipment.BigKettlebell
import io.github.paixent.gymtracker.core.gymengine.equipment.DumbbellPlace
import io.github.paixent.gymtracker.core.gymengine.equipment.FLOOR_DUMBBELLS
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.equipment.SMALL_RACK_COLUMNS
import io.github.paixent.gymtracker.core.gymengine.equipment.SMALL_RACK_FIRST_X
import io.github.paixent.gymtracker.core.gymengine.equipment.WIDE_RACK_COLUMNS
import io.github.paixent.gymtracker.core.gymengine.equipment.rackPlace
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseFrame
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseValues
import io.github.paixent.gymtracker.core.gymengine.exercise.STANDING
import io.github.paixent.gymtracker.core.gymengine.floorplan.Floorplan
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.solid.Tag

/** Was das Männchen gerade trägt: zwei Kurzhanteln, eine oder eine Kettlebell. */
internal class Load(val hold: Hold, val thing: HeldThing, val pickup: Pickup)

/** Haltungen vor dem Regal: davor stehen, hingreifen, anheben, tragen. */
internal class Pickup(val x: Double, val y: Double, val yaw: Double) {
    val standing = WorldPose()
    val reaching = WorldPose()
    val lifting = WorldPose()
    val carrying = WorldPose()
}

/** Sucht im Regal ein Gewicht aus und stellt das Männchen davor. */
internal class WeightShelf(private val machine: Machine, private val plan: Floorplan, private val random: SeededRandom, private val posing: Posing) {
    /** [places] zählt die Plätze im Regal, [standX] und [standY] sind im Gerät. */
    private class Choice(val tags: List<Tag>, val places: List<DumbbellPlace>, val standX: Double, val standY: Double)

    fun choose(hold: Hold): Load {
        val isPair = hold == Hold.DUMBBELLS
        val choice = when (machine.item) {
            Equipment.KETTLEBELLS -> {
                val handle = Vec3(BigKettlebell.CENTER.x, BigKettlebell.CENTER.y, 2.28 * BigKettlebell.RADIUS)
                Choice(listOf(Tag.KETTLEBELL), listOf(DumbbellPlace(handle, 0.13)), handle.x, 1.24)
            }
            Equipment.KURZHANTELN -> fromSmallRack(isPair)
            else -> fromWideRack(isPair)
        }
        val radii = choice.places.map { it.radius }
        val axis = machine.placement.direction(0.0, 1.0, 0.0, Point3())
        val thing = HeldThing(machine, if (isPair) choice.tags else choice.tags.takeLast(1), radii.first(), radii.last(), axis)
        return Load(hold, thing, pickup(choice, hold))
    }

    private fun fromSmallRack(isPair: Boolean): Choice {
        val first = if (machine.level == 1) 0 else 2
        val places = List(2) { if (machine.level == 1) FLOOR_DUMBBELLS[it] else rackPlace(first + it, SMALL_RACK_COLUMNS, SMALL_RACK_FIRST_X) }
        return Choice(List(2) { Tag.dumbbell(first + it) }, places, if (isPair) 0.5 else places[1].center.x, 1.26)
    }

    /** Neben dem breiten Regal kann etwas stehen, darum ein Paar, vor dem Platz ist. */
    private fun fromWideRack(isPair: Boolean): Choice {
        fun choice(first: Int): Choice {
            val places = List(2) { rackPlace(first + it, WIDE_RACK_COLUMNS) }
            val x = if (isPair) (places[0].center.x + places[1].center.x) / 2 else places[1].center.x
            return Choice(List(2) { Tag.dumbbell(first + it) }, places, x, 1.22)
        }
        val choices = (if (machine.level > 1) listOf(6, 8, 6, 10, 10) else listOf(6, 8, 6)).map(::choice)
        val p = Point3()
        val room = choices.map {
            machine.placement.point(it.standX, it.standY, 0.0, p)
            if (plan.isReachable(p.x, p.y)) plan.clearance(p.x, p.y, 0.4) else -1.0
        }
        val enough = minOf(0.22, room.max()) - 1e-6
        val good = choices.filterIndexed { i, _ -> room[i] > enough }
        return good[random.nextInt(good.size)]
    }

    private fun pickup(choice: Choice, hold: Hold): Pickup {
        val placement = machine.placement
        val at = placement.point(choice.standX, choice.standY, 0.0, Point3())
        val yaw = placement.yaw - 90
        val out = Pickup(at.x, at.y, yaw)
        val frame = PoseFrame(at.x, at.y, yaw)
        val isPair = hold == Hold.DUMBBELLS
        val centers = (if (isPair) choice.places else choice.places.takeLast(1)).map { placement.point(it.center) }
        posing.pose(WIDE, frame, null, out.standing)
        posing.pose(if (centers[0].z < 0.5) REACHING_LOW else REACHING, frame, null, out.reaching)
        val shelf = placement.direction(1.0, 0.0, 0.0, Point3())
        for (side in -1..1 step 2) {
            val limb = out.reaching.limb(side)
            limb.hand.set(if (isPair && side > 0) centers[1] else centers[0])
            if (!isPair) limb.hand.along(limb.hand, shelf, (if (hold == Hold.KETTLEBELL) 0.035 else 0.1) * side)
            if (hold == Hold.KETTLEBELL) limb.grip.set(shelf)
        }
        posing.pose(if (isPair) WIDE_WITH_DUMBBELLS else WIDE, frame, null, out.carrying)
        if (!isPair) posing.holdInFront(out.carrying, hold == Hold.KETTLEBELL)
        out.lifting.mix(out.reaching, out.carrying, 0.35)
        for (side in -1..1 step 2) {
            val hand = out.reaching.limb(side).hand
            out.lifting.limb(side).hand.set(hand.x, hand.y, hand.z + 0.16)
        }
        return out
    }

    companion object {
        // Ruhig stehen, mit freien Händen oder Hanteln daneben. Vor Regalen etwas breiter.
        val RELAXED = Exercise.poseOf(STANDING) { foot(0.0, 0.142, 0.0); arm(3.0, 9.0, 14.0) }
        val WITH_DUMBBELLS = Exercise.poseOf(STANDING) { foot(0.0, 0.142, 0.0); arm(2.0, 13.0, 12.0); grip(1.0, -0.1, 0.0) }
        val WIDE: PoseValues = Exercise.poseOf(STANDING) { foot(0.0, 0.16, 0.0); arm(3.0, 9.0, 14.0) }
        val WIDE_WITH_DUMBBELLS = Exercise.poseOf(STANDING) { foot(0.0, 0.16, 0.0); arm(2.0, 13.0, 12.0); grip(1.0, -0.1, 0.0) }

        private val REACHING = Exercise.poseOf(STANDING) {
            hips(-0.1, 0.93); lean = 34.0; bend = 9.0; head = 22.0; foot(0.0, 0.16, 0.0); hand(0.5, 0.2, 1.0)
            elbow(-0.4, 0.6, -1.0); grip(1.0, 0.0, 0.0)
        }
        private val REACHING_LOW = Exercise.poseOf(STANDING) {
            hips(-0.2, 0.56); lean = 58.0; bend = 12.0; head = 34.0; knee(1.0, 0.4, 0.0); foot(0.0, 0.16, 0.0); hand(0.5, 0.2, 1.0)
            elbow(-0.4, 0.6, -1.0); grip(1.0, 0.0, 0.0)
        }
    }
}
