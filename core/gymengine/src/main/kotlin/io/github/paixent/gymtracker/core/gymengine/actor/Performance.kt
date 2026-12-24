package io.github.paixent.gymtracker.core.gymengine.actor

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.PlacedItem
import io.github.paixent.gymtracker.core.gymengine.body.BodyShape
import io.github.paixent.gymtracker.core.gymengine.body.MachineDrive
import io.github.paixent.gymtracker.core.gymengine.body.PoseBlend
import io.github.paixent.gymtracker.core.gymengine.body.Torso
import io.github.paixent.gymtracker.core.gymengine.body.WorldPose
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.equipment.Ring
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercises
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.exercise.STANDING
import io.github.paixent.gymtracker.core.gymengine.floorplan.FloorPoint
import io.github.paixent.gymtracker.core.gymengine.geometry.Placement
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.solid.Group
import kotlin.math.atan2

/** Schreibt eine ganze Übung in ein Drehbuch: Gewicht holen, hingehen, in Haltung gehen, Sätze, wieder heraus. */
internal class Performance(private val script: Script, private val exercise: Exercise, private val sets: Int) {
    private val stage = script.stage
    private val plan = stage.plan
    private val posing = script.posing
    private val shape: BodyShape = posing.shape

    /** So wird das Gewicht für diese Übung getragen, null bei Übungen ohne. */
    private val carried: Hold? = exercise.hold?.let {
        if (it == Hold.DUMBBELLS) it else if (it.isDumbbell) Hold.ONE_DUMBBELL else if (it.isKettlebell) Hold.KETTLEBELL else null
    }

    /** Der Weg aus dem Boxring. */
    private var wayOut: List<FloorPoint> = emptyList()

    /** Falsch, wenn sich die Übung hier nicht machen lässt. */
    fun write(): Boolean {
        if (script.load != null && script.load!!.hold != carried) script.putBack()
        if (carried != null && script.load == null && !script.take(exercise.needs, carried)) return false
        if (exercise.walks > 0) return walkAround()
        val item = exercise.item ?: return trainAnywhere()
        val choices = stage.usable(item)
        if (choices.isEmpty()) return false
        val chosen = choices[script.random.nextInt(choices.size)]
        val machine = stage.machine(chosen)
        if (exercise.needsBar && !machine.has(Group.BAR)) return false
        return trainAt(chosen, machine)
    }

    /** Trägt die Gewichte von einer freien Stelle zur nächsten. */
    private fun walkAround(): Boolean {
        val width = plan.size.width.toDouble()
        val depth = plan.size.depth.toDouble()
        val spots = listOf(FloorPoint(width * 0.8, depth * 0.5), FloorPoint(width * 0.5, depth * 0.85), FloorPoint(width * 0.3, depth * 0.4))
        var walks = 0
        for (i in 0..exercise.walks) {
            val near = spots[i % 3]
            val from = script.stance.at
            val to = plan.freeSpot(near.x, near.y, 0.5) ?: continue
            if (to.distanceTo(from) <= 1.2 || !script.walkTo(to, atan2(to.y - from.y, to.x - from.x) * 180 / Math.PI)) continue
            script.idle(0.5)
            walks++
        }
        return walks > 1
    }

    private fun trainAnywhere(): Boolean {
        val source = script.load?.thing?.source
        val nearX = source?.let { it.cell.x + it.width / 2.0 } ?: script.stance.at.x
        val nearY = source?.let { it.cell.y + it.depth / 2.0 } ?: script.stance.at.y
        val at = plan.freeSpot(nearX, nearY, 0.75, script.random.nextInt(9)) ?: script.stance.at
        val frame = exercise.frame.movedTo(at.x, at.y)
        if (!script.walkTo(at, frame.yaw)) return false
        train(Station(exercise, null, frame, null, script.load, posing), null)
        return true
    }

    private fun trainAt(item: PlacedItem, machine: Machine): Boolean {
        val access = plan.access(item)!!
        val ownPlace = machine.placement
        // die Langhantel liegt gleich von beiden Seiten, die Box ist von allen vier Seiten gleich
        val quarters = if (exercise.isFromAnySide) access.index else if (item.item == Equipment.LANGHANTEL && access.index == 1) 2 else 0
        val place = ownPlace.turned(quarters, machine.cell.x + machine.width / 2.0, machine.cell.y + machine.depth / 2.0)
        val entry = exercise.otherEntry.takeIf { access.index == 1 } ?: exercise.entry
        val at = place.floorPoint(entry.x, entry.y)
        val yaw = entry.yaw + place.yaw
        val hasArrived = when (item.item) {
            Equipment.LAUFBAND -> stepOntoTreadmill(machine, access.index, at, yaw)
            Equipment.BOXRING -> climbIntoRing(ownPlace, at, yaw)
            else -> script.walkTo(at, yaw, script.standWithLoad(at, yaw, carried), walkable = item.takeIf { it.item == Equipment.MATTE })
        }
        if (!hasArrived) return false
        train(Station(exercise, machine, exercise.frame, place, script.load, posing), ownPlace)
        when (item.item) {
            Equipment.LAUFBAND -> stepOffTreadmill(machine)
            Equipment.BOXRING -> script.walk(listOf(script.stance.at) + wayOut, place.yaw, ground = ringGround(ownPlace))
            else -> Unit
        }
        return true
    }

    private fun treadmillGround(place: Placement): Ground {
        val q = Point3()
        return Ground { x, y ->
            place.inverse(x, y, 0.0, q)
            if (q.x > 0.8 && q.x < 2.92 && q.y > 0.06 && q.y < 0.94) exercise.frame.z else 0.0
        }
    }

    private fun stepOntoTreadmill(machine: Machine, accessIndex: Int, at: FloorPoint, yaw: Double): Boolean {
        val place = machine.placement
        if (accessIndex == 0) return script.walkTo(place.floorPoint(3.18, 0.5), yaw, ground = treadmillGround(place), then = listOf(at))
        val side = if (accessIndex == 1) 1 else -1
        val beside = place.floorPoint(1.86, 0.5 + side * 0.84)
        if (!script.walkTo(beside, place.yaw - 90 * side)) return false
        val height = exercise.frame.z
        val onBelt = script.stand(NARROW, at, yaw, height)
        stepAcross(onBelt, 1.25, machine)
        script.stance = Stance(at, yaw, onBelt, height, steppedFrom = beside)
        return true
    }

    private fun stepOffTreadmill(machine: Machine) {
        val place = machine.placement
        val beside = script.stance.steppedFrom
        if (beside == null) {
            script.walk(listOf(script.stance.at, place.floorPoint(3.22, 0.5)), place.yaw, ground = treadmillGround(place))
            return
        }
        val side = if (exercise.frame.y < place.inverse(beside.x, beside.y, 0.0, Point3()).y) -1 else 1
        val end = script.standing(beside, place.yaw - 90 * side)
        stepAcross(end.pose, 1.2, machine)
        script.stance = end
    }

    private fun stepAcross(to: WorldPose, seconds: Double, machine: Machine) {
        val from = script.stance.pose
        val between = WorldPose().mix(from, to, 0.5)
        script.segments += StepSegment(PoseBlend(from, between, to), shape.size, seconds, machine = machine)
    }

    /** Erst die Stufe vor dem Tor, dann der Ringboden. */
    private fun ringGround(place: Placement): Ground {
        val q = Point3()
        return Ground { x, y ->
            place.inverse(x, y, 0.0, q)
            if (q.x > 3.95 || q.y < 0.05 || q.y > 3.95) 0.0 else if (q.x > Ring.FRONT_X + 0.01) 0.17 else Ring.FLOOR_Z
        }
    }

    private fun climbIntoRing(place: Placement, at: FloorPoint, yaw: Double): Boolean {
        val outside = place.floorPoint(4.35, 1.85)
        val inside = place.floorPoint(3.15, 1.85)
        wayOut = listOf(inside, outside)
        return script.walkTo(outside, yaw, ground = ringGround(place), then = listOf(inside, at))
    }

    private fun train(station: Station, ownPlace: Placement?) {
        val standing = script.stance.pose
        val first = station.first
        val mounts = exercise.mounts.map { posing.pose(it, station.frame, station.place, WorldPose()) }
        val atBar = barPose(station, ownPlace, standing)
        val holdsMachine = exercise.hold.let { it == Hold.BAR || it == Hold.BAR_ON_BACK || it == Hold.ROPE || it == Hold.HANDLES }
        val mountSeconds = if (exercise.isFlowing) 0.15 else 0.55 + 0.3 * mounts.size
        val wayIn = if (exercise.isFlowing) PoseBlend(standing, standing) else PoseBlend(standing, *mounts.toTypedArray(), atBar ?: first)
        val grabsAtOnce = holdsMachine && atBar == null
        script.segments += MountSegment(station, wayIn, mountSeconds, isLeaving = false, grabsAtOnce)
        // beim Kreuzheben beginnt der erste Satz schon mit der Stange am Boden
        val isDeadlift = exercise === DEADLIFT
        val liftSeconds = if (exercise.isFromFloor) 1.0 else 0.85
        val lift = if (atBar == null || isDeadlift) null else liftPath(station, atBar)
        if (lift != null) script.segments += BarSegment(station, lift, liftSeconds, isReturning = false)
        writeSets(station, standing)
        if (lift != null) script.segments += BarSegment(station, lift.reversed(), liftSeconds, isReturning = true)
        val wayBack = if (isDeadlift) PoseBlend(first, *mounts.toTypedArray(), standing) else wayIn.reversed()
        script.segments += MountSegment(station, wayBack, mountSeconds * 0.95, isLeaving = true, grabsAtOnce)
    }

    private fun writeSets(station: Station, standing: WorldPose) {
        val count = if (exercise.isBreak || exercise.isWarmUp || exercise.stretchSeconds > 0) 1 else sets
        for (i in 1..count) {
            script.segments += TrainSegment(station, standing)
            if (i < count) script.segments += RestSegment(station, 1.6 + script.random.next(), script.bounce)
        }
    }

    /** Haltung an der Stange, solange sie noch liegt. Null bei Übungen ohne abgelegte Stange. */
    private fun barPose(station: Station, ownPlace: Placement?, standing: WorldPose): WorldPose? {
        val place = station.place ?: return null
        val rest = Machine.barRest(station.machine!!.item)
        if (exercise.isFromFloor) {
            val pose = deadliftPose(0, place)
            for (side in -1..1 step 2) place.point(rest.x - side * 0.34, rest.y, rest.z, pose.limb(side).hand)
            return pose
        }
        val frame = exercise.unrackAt ?: return null
        val pose = posing.pose(exercise, 0.0, frame, place, WorldPose())
        if (exercise.hold == Hold.BAR_ON_BACK) {
            stepUnderBar(pose, ownPlace!!.point(rest, Point3()), standing)
        } else {
            for (side in -1..1 step 2) ownPlace!!.point(rest.x, rest.y + side * 0.42, rest.z, pose.limb(side).hand)
        }
        return pose
    }

    /** Schiebt [pose] so, dass die Schultern genau unter der Stange [bar] sind. */
    private fun stepUnderBar(pose: WorldPose, bar: Point3, standing: WorldPose) {
        val torso = Torso()
        val back = Point3()
        for (side in -1..1 step 2) pose.limb(side).foot.set(standing.limb(side).foot)
        repeat(2) {
            torso.set(pose, shape).point(MachineDrive.BACK_X, 0.0, MachineDrive.BACK_Z, shape.size, back)
            pose.hips.set(pose.hips.x + bar.x - back.x, pose.hips.y + bar.y - back.y, pose.hips.z + bar.z - back.z)
        }
        torso.set(pose, shape)
        for (side in -1..1 step 2) torso.point(MachineDrive.BACK_X, 0.47 * side, MachineDrive.BACK_Z, shape.size, pose.limb(side).hand)
    }

    /** Vom Boden geht die Stange über den Stand am Ende des Kreuzhebens in die erste Haltung. */
    private fun liftPath(station: Station, atBar: WorldPose): PoseBlend =
        if (exercise.isFromFloor) PoseBlend(atBar, deadliftPose(2, station.place!!), station.first) else PoseBlend(atBar, station.first)

    private fun deadliftPose(key: Int, place: Placement) = posing.pose(DEADLIFT.keyPose(key), DEADLIFT.frame, place, WorldPose())

    private fun Placement.floorPoint(x: Double, y: Double): FloorPoint = point(x, y, 0.0, Point3()).let { FloorPoint(it.x, it.y) }

    private companion object {
        val DEADLIFT = Exercises.byId("kreuzheben")

        /** Schmaler Stand auf dem Laufband. */
        val NARROW = Exercise.poseOf(STANDING) { foot(0.0, 0.1, 0.0); arm(3.0, 9.0, 14.0) }
    }
}
